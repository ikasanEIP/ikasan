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
package org.ikasan.component.endpoint.quartz.consumer;

import org.ikasan.component.endpoint.quartz.recovery.service.ScheduledJobRecoveryService;
import org.junit.Test;
import org.jmock.Mockery;
import org.quartz.CronTrigger;
import org.quartz.Scheduler;
import org.quartz.Trigger;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * IKASAN-2833 - restoring the business schedule after recovery must keep the correlated triggers.
 */
public class CorrelatingScheduledConsumerRestoreTest
{
    private final Mockery mockery = new Mockery();

    @Test
    public void test_restore_business_triggers_are_correlated() throws Exception
    {
        CorrelatingScheduledConsumer consumer = new CorrelatingScheduledConsumer(
            mockery.mock(Scheduler.class), mockery.mock(ScheduledJobRecoveryService.class));
        CorrelatedScheduledConsumerConfiguration configuration = new CorrelatedScheduledConsumerConfiguration();
        configuration.setCronExpression("0/5 * * * * ?");
        configuration.setCorrelatingIdentifiers(List.of("A", "B"));
        consumer.setConfiguration(configuration);

        Set<Trigger> triggers = consumer.getBusinessTriggers("job", "group");

        assertEquals(2, triggers.size());
        assertTrue(triggers.stream().allMatch(CronTrigger.class::isInstance));
        int hash = "0/5 * * * * ?".hashCode();
        assertEquals(Set.of("job_A_" + hash, "job_B_" + hash),
            triggers.stream().map(t -> t.getKey().getName()).collect(Collectors.toSet()));
        assertEquals(Set.of("A", "B"),
            triggers.stream().map(t -> t.getJobDataMap().getString(CorrelatingScheduledConsumer.CORRELATION_ID)).collect(Collectors.toSet()));
    }

    @Test
    public void test_restore_business_triggers_without_correlation_ids_use_empty_correlation_id() throws Exception
    {
        CorrelatingScheduledConsumer consumer = new CorrelatingScheduledConsumer(
            mockery.mock(Scheduler.class), mockery.mock(ScheduledJobRecoveryService.class));
        CorrelatedScheduledConsumerConfiguration configuration = new CorrelatedScheduledConsumerConfiguration();
        configuration.setCronExpression("0/5 * * * * ?");
        consumer.setConfiguration(configuration);

        Set<Trigger> triggers = consumer.getBusinessTriggers("job", "group");

        assertEquals(1, triggers.size());
        assertEquals(CorrelatingScheduledConsumer.EMPTY_CORRELATION_ID,
            triggers.iterator().next().getJobDataMap().getString(CorrelatingScheduledConsumer.CORRELATION_ID));
    }
}
