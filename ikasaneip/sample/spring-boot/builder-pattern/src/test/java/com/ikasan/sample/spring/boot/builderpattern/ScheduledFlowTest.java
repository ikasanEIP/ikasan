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

import org.ikasan.spec.flow.Flow;
import org.ikasan.spec.flow.FlowElement;
import org.ikasan.spec.flow.FlowEvent;
import org.ikasan.spec.flow.FlowEventListener;
import org.ikasan.spec.module.Module;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests that events go through the concurrent splitter, its sub-flow and the rest of the Scheduled Flow.
 *
 * @author Ikasan Development Team
 */
@RunWith(SpringRunner.class)
@SpringBootTest(classes = {MyApplication.class},
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class ScheduledFlowTest
{
    private static final String SPLIT_THREAD = "sample-builder-pattern-Scheduled Flow-concurrentSplitter-split-";

    @Autowired
    private Module<Flow> moduleUnderTest;

    /** payloads and threads by the component they were seen after */
    private final Map<String, List<Object>> payloads = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> threads = new ConcurrentHashMap<>();

    @After
    public void stop()
    {
        moduleUnderTest.getFlow("Scheduled Flow").stop();
    }

    @Test
    public void test_scheduled_flow_with_concurrent_splitter()
    {
        Flow flow = moduleUnderTest.getFlow("Scheduled Flow");
        flow.setFlowListener(new RecordingListener());
        flow.start();

        await().atMost(30, TimeUnit.SECONDS).until(() -> payloads.containsKey("producer"));
        assertEquals("running", flow.getState());
        flow.stop();
        assertEquals("stopped", flow.getState());

        List<Object> joined = payloads.get("producer");
        assertEquals(Set.of("ONE", "TWO", "THREE"), Set.copyOf((List<Object>)joined.get(0)));
        assertEquals("three splits for each event", joined.size() * 3, payloads.get("splitProducer").size());
        assertTrue(threads.toString(), threads.get("splitProducer").stream().allMatch(name -> name.startsWith(SPLIT_THREAD)));
        assertTrue(threads.toString(), threads.get("producer").stream().noneMatch(name -> name.startsWith(SPLIT_THREAD)));

        await().atMost(10, TimeUnit.SECONDS).until(() -> Thread.getAllStackTraces().keySet().stream()
            .noneMatch(thread -> thread.getName().startsWith(SPLIT_THREAD)));
    }

    private class RecordingListener implements FlowEventListener
    {
        @Override
        public void beforeFlowElement(String moduleName, String flowName, FlowElement flowElement, FlowEvent event)
        {
        }

        @Override
        public void afterFlowElement(String moduleName, String flowName, FlowElement flowElement, FlowEvent event)
        {
            threads.computeIfAbsent(flowElement.getComponentName(), name -> ConcurrentHashMap.newKeySet()).add(Thread.currentThread().getName());
            payloads.computeIfAbsent(flowElement.getComponentName(), name -> new CopyOnWriteArrayList<>()).add(event.getPayload());
        }
    }
}
