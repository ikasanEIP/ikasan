/*
 * $Id$
 * $URL$
 * 
 * ====================================================================
 * Ikasan Enterprise Integration Platform
 * 
 * Distributed under the Modified BSD License.
 * Copyright notice: The copyright for this software and a full listing 
 * of individual contributors are as shown in the packaged copyright.txt 
 * file. 
 * 
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without 
 * modification, are permitted provided that the following conditions are met:
 *
 *  - Redistributions of source code must retain the above copyright notice, 
 *    this list of conditions and the following disclaimer.
 *
 *  - Redistributions in binary form must reproduce the above copyright notice, 
 *    this list of conditions and the following disclaimer in the documentation 
 *    and/or other materials provided with the distribution.
 *
 *  - Neither the name of the ORGANIZATION nor the names of its contributors may
 *    be used to endorse or promote products derived from this software without 
 *    specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" 
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE 
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE 
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE 
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL 
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR 
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER 
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE 
 * USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 * ====================================================================
 */
package org.ikasan.trigger.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.ikasan.spec.flow.FlowEvent;
import org.ikasan.wiretap.serialiser.PayloadTextLimiter;
import org.ikasan.wiretap.serialiser.WiretapSerialiserService;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import org.slf4j.LoggerFactory;

import java.util.HashMap;

/**
 * Test that the logging wiretap job logs a bounded payload.
 *
 * @author Ikasan Development Team
 */
public class LoggingEventJobTest
{
    private final Logger logger = (Logger) LoggerFactory.getLogger(LoggingEventJob.class);

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private Level level;

    @Before
    public void setup()
    {
        level = logger.getLevel();
        logger.setLevel(Level.INFO);
        appender.start();
        logger.addAppender(appender);
    }

    @After
    public void teardown()
    {
        logger.detachAppender(appender);
        logger.setLevel(level);
    }

    @Test
    public void logs_identifiers_and_the_payload_cut_to_the_limit()
    {
        LoggingEventJob job = new LoggingEventJob(new WiretapSerialiserService(new HashMap<>(), new PayloadTextLimiter(true, 5)));

        job.execute("before component", "module", "flow", flowEvent("0123456789"), new HashMap<>());

        Assert.assertEquals(1, appender.list.size());
        String message = appender.list.get(0).getFormattedMessage();
        Assert.assertTrue(message, message.contains("module=[module] flow=[flow] location=[before component]"));
        Assert.assertTrue(message, message.contains("identifier=id, relatedIdentifier=relatedId"));
        Assert.assertTrue(message, message.contains("payload=01234...[truncated: stored 5 of 10 characters]]"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void needs_a_serialiser()
    {
        new LoggingEventJob(null);
    }

    @SuppressWarnings("unchecked")
    private static FlowEvent flowEvent(Object payload)
    {
        FlowEvent flowEvent = Mockito.mock(FlowEvent.class);
        Mockito.when(flowEvent.getIdentifier()).thenReturn("id");
        Mockito.when(flowEvent.getRelatedIdentifier()).thenReturn("relatedId");
        Mockito.when(flowEvent.getTimestamp()).thenReturn(1L);
        Mockito.when(flowEvent.getPayload()).thenReturn(payload);
        return flowEvent;
    }
}
