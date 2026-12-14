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

import org.ikasan.component.endpoint.quartz.consumer.ScheduledConsumer;
import org.ikasan.flow.visitorPattern.VisitingInvokerFlow;
import org.ikasan.recovery.ScheduledRecoveryManager;
import org.ikasan.spec.flow.Flow;
import org.ikasan.spec.module.Module;
import org.ikasan.testharness.flow.jms.ActiveMqHelper;
import org.ikasan.testharness.flow.jms.MessageListenerVerifier;
import org.ikasan.testharness.flow.rule.IkasanFlowTestRule;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestName;
import org.junit.runner.RunWith;
import org.quartz.CronTrigger;
import org.quartz.Scheduler;
import org.quartz.Trigger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jms.config.JmsListenerEndpointRegistry;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.Set;

import static org.awaitility.Awaitility.await;
import static org.ikasan.spec.flow.Flow.RECOVERING;
import static org.ikasan.spec.flow.Flow.RUNNING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

/**
 * IKASAN-2833 flow level regression tests.
 *
 * Reproduces a scheduled flow that fails on an event (event based recovery), then fails again whilst the
 * recovery manager restarts the flow (switching to start based recovery), and finally restarts successfully.
 *
 * On a successful start based recovery the consumer is started whilst the recovery manager is still recovering,
 * so only a one-shot recovery callback trigger is scheduled. Both the flow and the recovery manager then cancel the
 * recovery before that one-shot fires. The flow must still return to its business (cron) schedule afterwards.
 */
@RunWith(SpringRunner.class)
@SpringBootTest(classes = {Application.class},
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@Sql(scripts = {"/cleanErrorTables.sql"}, executionPhase = AFTER_TEST_METHOD)
public class ScheduledFlowStartRecoveryFlowTest extends BaseRecoveryManagerFlowTest
{
    private static final Logger logger = LoggerFactory.getLogger(ScheduledFlowStartRecoveryFlowTest.class);

    private static final String FLOW_NAME = "Scheduled To Jms Flow";

    @Autowired
    public Module<Flow> moduleUnderTest;

    @Autowired
    public JmsListenerEndpointRegistry registry;

    @Value("${jms.provider.url}")
    private String brokerUrl;

    private MessageListenerVerifier messageListenerVerifier;

    private ScheduledRecoveryManager recoveryManager;

    private ScheduledConsumer consumer;

    @Rule
    public TestName name = new TestName();

    @Before
    public void setup()
    {
        ExceptionToggle.reset();
        FakeDataProvider.reset();
        messageListenerVerifier = new MessageListenerVerifier(brokerUrl, "sftp.private.jms.queue", registry);
        messageListenerVerifier.start();

        this.flowTestRule = new IkasanFlowTestRule(true);
        flowTestRule.withFlow(moduleUnderTest.getFlow(FLOW_NAME));
        VisitingInvokerFlow flow = (VisitingInvokerFlow) moduleUnderTest.getFlow(FLOW_NAME);
        recoveryManager = (ScheduledRecoveryManager) ReflectionTestUtils.getField(flow, "recoveryManager");
        consumer = (ScheduledConsumer) flowTestRule.getComponent("Scheduled Consumer");
        logger.info("running test: " + name.getMethodName());
    }

    @After
    public void teardown()
    {
        ExceptionToggle.reset();
        messageListenerVerifier.stop();
        FakeDataProvider.reset();
        String currentState = flowTestRule.getFlowState();
        if (currentState.equals(RECOVERING) || currentState.equals(RUNNING))
        {
            flowTestRule.stopFlow();
        }
        new ActiveMqHelper().removeAllMessages();
    }

    /**
     * Non eager: after event recovery -> failed restart -> successful restart, the cron schedule must keep firing.
     */
    @Test
    public void test_event_recovery_then_start_failure_then_success_restores_cron_schedule() throws Exception
    {
        consumer.getConfiguration().setCronExpression("0/1 * * * * ? *");
        consumer.getConfiguration().setEager(false);
        consumer.getConfiguration().setPersistentRecovery(false);
        for(int i=0; i<200; i++)
        {
            FakeDataProvider.add("message " + i);
        }

        flowTestRule.startFlow();
        awaitPublished(1);

        driveEventRecoveryThenStartFailureThenSuccess();

        // the flow must keep consuming on the business schedule after recovery
        int publishedAfterRecovery = messageListenerVerifier.getCaptureResults().size();
        awaitPublished(publishedAfterRecovery + 3);

        assertBusinessScheduleRestored();
    }

    /**
     * Eager: the one-shot recovery callback starts an eager chain. Once data is exhausted the chain must hand
     * back to the cron schedule so later data is still consumed.
     */
    @Test
    public void test_eager_event_recovery_then_start_failure_then_success_restores_cron_schedule() throws Exception
    {
        consumer.getConfiguration().setCronExpression("0/2 * * * * ? *");
        consumer.getConfiguration().setEager(true);
        consumer.getConfiguration().setPersistentRecovery(false);
        FakeDataProvider.add("message 1");

        flowTestRule.startFlow();
        awaitPublished(1);

        FakeDataProvider.add("message 2");
        FakeDataProvider.add("message 3");
        driveEventRecoveryThenStartFailureThenSuccess();

        // the recovery callback + eager chain drains the outstanding data
        awaitPublished(3);
        await().atMost(Duration.ofSeconds(30)).until(() -> FakeDataProvider.size() == 0);

        // let the eager chain see 'no more data' and hand back to the business schedule
        await().pollDelay(Duration.ofSeconds(3)).atMost(Duration.ofSeconds(30))
            .untilAsserted(this::assertBusinessScheduleRestored);

        // new data must be picked up by the restored cron schedule
        FakeDataProvider.add("message 4");
        awaitPublished(4);
    }

    /**
     * Fail an event (event based recovery), then fail the restart (start based recovery) a few times,
     * then let the restart succeed.
     */
    private void driveEventRecoveryThenStartFailureThenSuccess()
    {
        ExceptionToggle.setThrowScheduledFlowStartException(true);
        ExceptionToggle.setThrowRetryException(true);

        await().pollInterval(Duration.ofMillis(10)).atMost(Duration.ofSeconds(30))
            .untilAsserted(() -> assertEquals(RECOVERING, flowTestRule.getFlowState()));

        // wait until the flow has been through a few failed restarts so we are in start based recovery
        await().pollInterval(Duration.ofMillis(10)).atMost(Duration.ofSeconds(30))
            .until(() -> recoveryManager.isFlowStartBasedRecovery()
                && ((Integer) ReflectionTestUtils.getField(recoveryManager, "recoveryAttempts")) >= 3);

        // turn off the event failure first so the next successful restart also processes cleanly
        ExceptionToggle.setThrowRetryException(false);
        ExceptionToggle.setThrowScheduledFlowStartException(false);

        await().pollInterval(Duration.ofMillis(10)).atMost(Duration.ofSeconds(30))
            .until(() -> !recoveryManager.isRecovering());
    }

    private void awaitPublished(int expected)
    {
        await().pollInterval(Duration.ofMillis(100)).atMost(Duration.ofSeconds(30))
            .untilAsserted(() -> assertTrue("expected at least " + expected + " published messages but flow state is "
                    + flowTestRule.getFlowState() + " with triggers " + consumer.getTriggers(),
                messageListenerVerifier.getCaptureResults().size() >= expected));
    }

    private void assertBusinessScheduleRestored() throws Exception
    {
        assertEquals(RUNNING, flowTestRule.getFlowState());
        Set<Trigger> triggers = consumer.getTriggers();
        assertTrue("expected a business cron trigger but found " + triggers,
            triggers.stream().anyMatch(CronTrigger.class::isInstance));
        assertEquals(0, getNumberOfCurrentScheduledRecoveryJobs(
            (Scheduler) ReflectionTestUtils.getField(recoveryManager, "scheduler")));
    }
}
