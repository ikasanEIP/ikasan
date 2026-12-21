/*
 *  ====================================================================
 *  Ikasan Enterprise Integration Platform
 *
 *  Distributed under the Modified BSD License.
 *  Copyright notice: The copyright for this software and a full listing
 *  of individual contributors are as shown in the packaged copyright.txt
 *  file.
 *
 *  All rights reserved.
 *
 *  Redistribution and use in source and binary forms, with or without
 *  modification, are permitted provided that the following conditions are met:
 *
 *   - Redistributions of source code must retain the above copyright notice,
 *     this list of conditions and the following disclaimer.
 *
 *   - Redistributions in binary form must reproduce the above copyright notice,
 *     this list of conditions and the following disclaimer in the documentation
 *     and/or other materials provided with the distribution.
 *
 *   - Neither the name of the ORGANIZATION nor the names of its contributors may
 *     be used to endorse or promote products derived from this software without
 *     specific prior written permission.
 *
 *  THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 *  AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 *  IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 *  DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 *  FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 *  DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 *  SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 *  CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 *  OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE
 *  USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *  ====================================================================
 *
 */
package com.ikasan.sample.spring.boot.builderpattern;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.ikasan.spec.flow.Flow;
import org.ikasan.spec.module.Module;
import org.ikasan.spec.trigger.Trigger;
import org.ikasan.spec.trigger.TriggerRelationship;
import org.ikasan.testharness.flow.jms.ActiveMqHelper;
import org.ikasan.testharness.flow.jms.MessageListenerVerifier;
import org.ikasan.testharness.flow.rule.IkasanFlowTestRule;
import org.ikasan.trigger.service.LoggingEventJob;
import org.ikasan.wiretap.listener.JobAwareFlowEventListener;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jms.config.JmsListenerEndpointRegistry;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.junit4.SpringRunner;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.with;
import static org.ikasan.spec.flow.Flow.RECOVERING;
import static org.ikasan.spec.flow.Flow.RUNNING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * The wiretap and log triggers set in application.properties
 * ({@code ikasan.module.activator.wiretap.triggers} and {@code logTriggers}) are created when the module starts, and
 * the log trigger writes each event to the module log.
 */
@RunWith(SpringRunner.class)
@SpringBootTest(classes = {Application.class}, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
public class ScheduledFlowTriggersTest
{
    private static final String FLOW = "Scheduled To Jms Flow";

    private static final String CONSUMER = "Scheduled Consumer";

    @Autowired
    private Module<Flow> moduleUnderTest;

    @Autowired
    @Qualifier("wiretapFlowEventListener")
    private JobAwareFlowEventListener triggerService;

    @Autowired
    private JmsListenerEndpointRegistry registry;

    @Value("${jms.provider.url}")
    private String brokerUrl;

    private MessageListenerVerifier messageListenerVerifier;

    private IkasanFlowTestRule flowTestRule;

    private final ListAppender<ILoggingEvent> loggedEvents = new ListAppender<>();

    private final Logger loggingEventJobLogger = (Logger) LoggerFactory.getLogger(LoggingEventJob.class);

    @Before
    public void setup()
    {
        messageListenerVerifier = new MessageListenerVerifier(brokerUrl, "sftp.private.jms.queue", registry);
        messageListenerVerifier.start();
        loggedEvents.start();
        loggingEventJobLogger.addAppender(loggedEvents);
    }

    @After
    public void teardown()
    {
        loggingEventJobLogger.detachAppender(loggedEvents);
        messageListenerVerifier.stop();
        FakeDataProvider.reset();
        if (flowTestRule != null)
        {
            String currentState = flowTestRule.getFlowState();
            if (currentState.equals(RECOVERING) || currentState.equals(RUNNING))
            {
                flowTestRule.stopFlow();
            }
        }
        new ActiveMqHelper().removeAllMessages();
    }

    @Test
    public void wiretap_and_log_triggers_from_the_properties_are_created_at_start()
    {
        List<String> jobs = triggerService.getTriggers(moduleUnderTest.getName(), FLOW, TriggerRelationship.AFTER,
            CONSUMER).stream().map(Trigger::getJobName).sorted().toList();
        assertEquals(List.of("loggingJob", "wiretapJob"), jobs);
    }

    @Test
    public void log_trigger_writes_each_event_to_the_module_log()
    {
        flowTestRule = new IkasanFlowTestRule();
        flowTestRule.withFlow(moduleUnderTest.getFlow(FLOW));
        FakeDataProvider.add("message 1");
        flowTestRule.consumer(CONSUMER)
            .broker("Exception Generating Broker")
            .producer("Scheduled Jms Producer");

        flowTestRule.startFlow();
        with().pollInterval(500, TimeUnit.MILLISECONDS).and().await().atMost(60, TimeUnit.SECONDS)
            .untilAsserted(() -> assertEquals(RUNNING, flowTestRule.getFlowState()));
        flowTestRule.fireScheduledConsumer();
        with().pollInterval(500, TimeUnit.MILLISECONDS).and().await().atMost(60, TimeUnit.SECONDS)
            .untilAsserted(() -> assertEquals(1, messageListenerVerifier.getCaptureResults().size()));
        flowTestRule.assertIsSatisfied();

        List<ILoggingEvent> logged = List.copyOf(loggedEvents.list);
        assertEquals("one event passed the consumer: " + logged, 1, logged.size());
        assertEquals(Level.INFO, logged.get(0).getLevel());
        String message = logged.get(0).getFormattedMessage();
        assertTrue(message, message.contains("module=[" + moduleUnderTest.getName() + "] flow=[" + FLOW + "]"));
        assertTrue(message, message.contains(CONSUMER));
    }
}
