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
package org.ikasan.history.service;

import org.ikasan.history.dao.MessageHistoryDao;
import org.ikasan.history.model.MetricEvent;
import org.ikasan.spec.flow.FlowEvent;
import org.ikasan.spec.wiretap.WiretapSerialiser;
import org.ikasan.wiretap.serialiser.PayloadTextLimiter;
import org.ikasan.wiretap.serialiser.WiretapSerialiserService;
import org.junit.Assert;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.HashMap;

/**
 * Test the limit on the payload that a message history snapshot stores.
 *
 * @author Ikasan Development Team
 */
public class MessageHistorySnapPayloadLimitTest
{
    private final MessageHistoryDao messageHistoryDao = Mockito.mock(MessageHistoryDao.class);

    @Test
    public void snapshot_cuts_the_payload_to_the_limit()
    {
        WiretapSerialiser<Object,String> serialiser = new WiretapSerialiserService(new HashMap<>(), new PayloadTextLimiter(true, 8));
        MessageHistoryServiceImpl service = new MessageHistoryServiceImpl(messageHistoryDao, serialiser);

        service.snapMetricEvent(flowEvent(new byte[1024]), "component", "module", "flow", 0L);

        String stored = savedEvent().getEvent();
        Assert.assertTrue(stored, stored.endsWith("...[truncated: stored 8 of 1024 bytes]"));
        Assert.assertEquals(8 + "...[truncated: stored 8 of 1024 bytes]".length(), stored.length());
    }

    @Test
    public void snapshot_with_a_failing_serialiser_stores_a_marker()
    {
        WiretapSerialiser<Object,String> serialiser = source -> { throw new IllegalStateException("broken"); };
        MessageHistoryServiceImpl service = new MessageHistoryServiceImpl(messageHistoryDao, serialiser);

        service.snapMetricEvent(flowEvent("payload"), "component", "module", "flow", 0L);

        Assert.assertEquals("[payload of type java.lang.String not stored: java.lang.IllegalStateException]", savedEvent().getEvent());
    }

    @Test
    public void snapshot_stores_no_payload_when_persist_is_off()
    {
        WiretapSerialiser<Object,String> serialiser = new WiretapSerialiserService(new HashMap<>(), new PayloadTextLimiter(false, 0));
        MessageHistoryServiceImpl service = new MessageHistoryServiceImpl(messageHistoryDao, serialiser);

        service.snapMetricEvent(flowEvent("payload"), "component", "module", "flow", 0L);

        Assert.assertEquals(PayloadTextLimiter.NOT_STORED, savedEvent().getEvent());
    }

    private MetricEvent savedEvent()
    {
        ArgumentCaptor<MetricEvent> captor = ArgumentCaptor.forClass(MetricEvent.class);
        Mockito.verify(messageHistoryDao).save(captor.capture());
        return captor.getValue();
    }

    @SuppressWarnings("unchecked")
    private static FlowEvent<String,Object> flowEvent(Object payload)
    {
        FlowEvent<String,Object> flowEvent = Mockito.mock(FlowEvent.class);
        Mockito.when(flowEvent.getIdentifier()).thenReturn("id");
        Mockito.when(flowEvent.getRelatedIdentifier()).thenReturn("relatedId");
        Mockito.when(flowEvent.getTimestamp()).thenReturn(1L);
        Mockito.when(flowEvent.getPayload()).thenReturn(payload);
        return flowEvent;
    }
}
