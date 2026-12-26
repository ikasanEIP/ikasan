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

import org.ikasan.spec.flow.FlowElement;
import org.ikasan.spec.flow.FlowEvent;
import org.ikasan.spec.module.ModuleService;
import org.ikasan.spec.trigger.Trigger;
import org.ikasan.spec.trigger.TriggerRelationship;
import org.ikasan.spec.wiretap.WiretapDao;
import org.ikasan.spec.wiretap.WiretapEvent;
import org.ikasan.trigger.dao.TriggerDao;
import org.ikasan.trigger.model.TriggerImpl;
import org.ikasan.wiretap.listener.JobAwareFlowEventListener;
import org.ikasan.wiretap.model.WiretapEventFactoryDefaultImpl;
import org.ikasan.wiretap.serialiser.WiretapSerialiserService;
import org.ikasan.wiretap.service.WiretapServiceImpl;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tests wiretaps from the listener to the DAO, on threads with and without the event's transaction.
 *
 * @author Ikasan Development Team
 */
public class WiretapEventJobTest
{
    private final WiretapDao wiretapDao = Mockito.mock(WiretapDao.class);
    private final FlowEventJob otherJob = Mockito.mock(FlowEventJob.class, Mockito.CALLS_REAL_METHODS);
    private final FlowElement<?> flowElement = Mockito.mock(FlowElement.class);
    private final FlowEvent<String, Object> event = Mockito.mock(FlowEvent.class);
    private final StringBuilder payload = new StringBuilder("as it was");

    private JobAwareFlowEventListener listener;

    @Before
    public void setup()
    {
        Mockito.when(flowElement.getComponentName()).thenReturn("component");
        Mockito.when(event.getIdentifier()).thenReturn("id");
        Mockito.when(event.getPayload()).thenAnswer(invocation -> payload.toString());

        List<Trigger> triggers = new ArrayList<>();
        for(TriggerRelationship relationship:List.of(TriggerRelationship.BEFORE, TriggerRelationship.AFTER))
        {
            for(String job:List.of("wiretapJob", "otherJob"))
            {
                triggers.add(new TriggerImpl("module", "flow", relationship.getDescription(), job, "component",
                    new HashMap<>(Map.of(WiretapEventJob.TIME_TO_LIVE_PARAM, "10"))));
            }
        }
        TriggerDao triggerDao = Mockito.mock(TriggerDao.class);
        Mockito.when(triggerDao.findAll()).thenReturn(triggers);

        FlowEventJob wiretapJob = new WiretapEventJob(new WiretapServiceImpl(wiretapDao, Mockito.mock(ModuleService.class),
            new WiretapEventFactoryDefaultImpl(new WiretapSerialiserService(new HashMap<>()))));
        listener = new JobAwareFlowEventListener(new HashMap<>(Map.of("wiretapJob", wiretapJob, "otherJob", otherJob)), triggerDao, null, null);
    }

    @Test
    public void wiretap_is_saved_at_once_on_the_thread_with_the_transaction()
    {
        listener.beforeFlowElement("module", "flow", flowElement, event);
        listener.afterFlowElement("module", "flow", flowElement, event);
        Mockito.verify(wiretapDao, Mockito.times(2)).save(Mockito.any(WiretapEvent.class));
    }

    @Test
    public void wiretap_is_captured_now_and_only_saved_by_the_transactional_work()
    {
        List<Runnable> transactionalWork = new ArrayList<>();
        listener.beforeFlowElement("module", "flow", flowElement, event, transactionalWork::add);
        payload.append(" changed later");
        listener.afterFlowElement("module", "flow", flowElement, event, transactionalWork::add);

        Mockito.verifyNoInteractions(wiretapDao);
        Assert.assertEquals(2, transactionalWork.size());

        transactionalWork.forEach(Runnable::run);
        ArgumentCaptor<WiretapEvent> saved = ArgumentCaptor.forClass(WiretapEvent.class);
        Mockito.verify(wiretapDao, Mockito.times(2)).save(saved.capture());
        Assert.assertEquals("as it was", saved.getAllValues().get(0).getEvent());
        Assert.assertEquals("before component", saved.getAllValues().get(0).getComponentName());
        Assert.assertEquals("as it was changed later", saved.getAllValues().get(1).getEvent());
        Assert.assertEquals("after component", saved.getAllValues().get(1).getComponentName());
    }

    @Test
    public void other_jobs_are_executed_at_once()
    {
        listener.beforeFlowElement("module", "flow", flowElement, event, work -> {});
        Mockito.verify(otherJob).execute(Mockito.eq("before component"), Mockito.eq("module"), Mockito.eq("flow"), Mockito.eq(event), Mockito.anyMap());
    }
}
