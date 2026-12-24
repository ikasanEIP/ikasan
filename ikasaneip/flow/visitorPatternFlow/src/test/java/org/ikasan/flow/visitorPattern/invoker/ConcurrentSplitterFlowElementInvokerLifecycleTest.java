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
package org.ikasan.flow.visitorPattern.invoker;

import org.ikasan.flow.event.FlowEventFactory;
import org.ikasan.flow.visitorPattern.DefaultFlowInvocationContext;
import org.ikasan.flow.visitorPattern.FlowElementImpl;
import org.ikasan.flow.visitorPattern.InvalidFlowException;
import org.ikasan.spec.component.endpoint.Producer;
import org.ikasan.spec.component.splitting.Splitter;
import org.ikasan.spec.flow.FlowElement;
import org.ikasan.spec.flow.FlowEvent;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Tests the threads and the transitions of the <code>ConcurrentSplitterFlowElementInvoker</code> with real components.
 *
 * @author Ikasan Development Team
 */
public class ConcurrentSplitterFlowElementInvokerLifecycleTest
{
    private static final String THREAD_NAME = "module-flow-splitter-split-";

    private final ConcurrentSplitterFlowElementInvoker invoker = new ConcurrentSplitterFlowElementInvoker();

    private final List<Object> subFlowPayloads = Collections.synchronizedList(new ArrayList<>());
    private final Set<String> subFlowThreads = Collections.synchronizedSet(new TreeSet<>());
    private final List<Object> mainFlowPayloads = Collections.synchronizedList(new ArrayList<>());

    private final FlowElement<?> subFlow = producer("subFlowProducer", payload -> {
        subFlowPayloads.add(payload);
        subFlowThreads.add(Thread.currentThread().getName());
    });
    private final FlowElement<?> mainFlow = producer("mainFlowProducer", mainFlowPayloads::add);

    @After
    public void stop()
    {
        invoker.stop();
    }

    @Test
    public void start_creates_the_configured_threads_and_stop_releases_them() throws Exception
    {
        FlowElement splitter = splitter(FlowElement.SUBFLOW_TRANSITION_NAME, awaitOthers(3));
        invoker.getConfiguration().setConcurrentThreads(3);
        invoker.start("module", "flow", splitter);

        // only completes if all 3 splits are in the sub-flow at the same time
        invoke(splitter, "one", "two", "three");
        Assert.assertEquals(3, splitThreads().size());

        invoker.stop();
        assertNoSplitThreads();
    }

    @Test
    public void restart_uses_the_configuration_at_that_time() throws Exception
    {
        invoker.getConfiguration().setConcurrentThreads(1);
        FlowElement splitter = splitter(FlowElement.SUBFLOW_TRANSITION_NAME, subFlow);
        invoker.start("module", "flow", splitter);
        invoke(splitter, "one", "two");
        Assert.assertEquals(Set.of(THREAD_NAME + 1), subFlowThreads);
        invoker.stop();

        invoker.getConfiguration().setConcurrentThreads(4);
        splitter = splitter(FlowElement.SUBFLOW_TRANSITION_NAME, awaitOthers(4));
        invoker.start("module", "flow", splitter);
        invoke(splitter, "one", "two", "three", "four");
        Assert.assertEquals(4, splitThreads().size());
    }

    @Test
    public void start_when_already_started_keeps_the_threads()
    {
        FlowElement splitter = splitter(FlowElement.SUBFLOW_TRANSITION_NAME, subFlow);
        invoker.getConfiguration().setConcurrentThreads(1);
        invoker.start("module", "flow", splitter);
        invoke(splitter, "one");
        Set<Thread> threads = splitThreads();

        invoker.start("module", "flow", splitter);
        invoke(splitter, "two");
        Assert.assertEquals(threads, splitThreads());
    }

    @Test
    public void invoke_when_not_started_is_refused()
    {
        FlowElement splitter = splitter(FlowElement.SUBFLOW_TRANSITION_NAME, subFlow);
        Assert.assertThrows(IllegalStateException.class, () -> invoke(splitter, "one"));

        invoker.start("module", "flow", splitter);
        invoker.stop();
        Assert.assertThrows(IllegalStateException.class, () -> invoke(splitter, "one"));
        Assert.assertTrue(subFlowPayloads.isEmpty());
    }

    @Test
    public void start_without_threads_is_refused()
    {
        invoker.getConfiguration().setConcurrentThreads(0);
        FlowElement splitter = splitter(FlowElement.SUBFLOW_TRANSITION_NAME, subFlow);
        Assert.assertThrows(IllegalArgumentException.class, () -> invoker.start("module", "flow", splitter));
    }

    @Test(timeout = 60000)
    public void stop_does_not_leave_the_event_waiting_for_its_splits() throws Exception
    {
        CountDownLatch inSubFlow = new CountDownLatch(1);
        FlowElement splitter = splitter(FlowElement.SUBFLOW_TRANSITION_NAME, producer("blocked", payload -> {
            inSubFlow.countDown();
            try
            {
                new CountDownLatch(1).await();
            }
            catch(InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }
        }));
        invoker.getConfiguration().setConcurrentThreads(1);
        invoker.start("module", "flow", splitter);

        ExecutorService consumer = Executors.newSingleThreadExecutor();
        try
        {
            var event = consumer.submit(() -> invoke(splitter, "one", "two", "three"));
            inSubFlow.await();
            invoker.stop();
            Assert.assertThrows(java.util.concurrent.ExecutionException.class, () -> event.get(10, TimeUnit.SECONDS));
            assertNoSplitThreads();
        }
        finally
        {
            consumer.shutdownNow();
        }
    }

    @Test
    public void provided_threads_are_kept_until_destroyed()
    {
        ExecutorService provided = Executors.newFixedThreadPool(1);
        ConcurrentSplitterFlowElementInvoker withProvided = new ConcurrentSplitterFlowElementInvoker(provided);
        FlowElement splitter = splitter(withProvided, Map.of(FlowElement.SUBFLOW_TRANSITION_NAME, subFlow));
        withProvided.start("module", "flow", splitter);
        withProvided.stop();
        Assert.assertFalse(provided.isShutdown());

        withProvided.destroy();
        Assert.assertTrue(provided.isShutdown());
    }

    @Test
    public void subFlow_and_default_joins_then_continues_with_the_main_flow()
    {
        FlowElement splitter = splitter(invoker, Map.of(FlowElement.SUBFLOW_TRANSITION_NAME, subFlow, FlowElement.DEFAULT_TRANSITION_NAME, mainFlow));
        invoker.getConfiguration().setSendSplitsAsSinglePayload(true);
        invoker.start("module", "flow", splitter);
        invoke(splitter, "one", "two");

        Assert.assertEquals(Set.of("one", "two"), Set.copyOf(subFlowPayloads));
        Assert.assertEquals(1, mainFlowPayloads.size());
        Assert.assertEquals(Set.of("one", "two"), Set.copyOf((List)mainFlowPayloads.get(0)));
    }

    @Test
    public void subFlow_only_ends_after_the_sub_flow()
    {
        FlowElement splitter = splitter(FlowElement.SUBFLOW_TRANSITION_NAME, subFlow);
        invoker.start("module", "flow", splitter);
        invoke(splitter, "one", "two");
        Assert.assertEquals(2, subFlowPayloads.size());
        Assert.assertEquals(Set.of("one", "two"), Set.copyOf(subFlowPayloads));
    }

    @Test
    public void default_only_invokes_everything_after_the_splitter_once_for_each_split_on_the_split_threads()
    {
        FlowElement splitter = splitter(FlowElement.DEFAULT_TRANSITION_NAME, subFlow);
        invoker.start("module", "flow", splitter);
        invoke(splitter, "one", "two");
        Assert.assertEquals(2, subFlowPayloads.size());
        Assert.assertEquals(Set.of("one", "two"), Set.copyOf(subFlowPayloads));
        Assert.assertTrue(subFlowThreads.toString(), subFlowThreads.stream().allMatch(name -> name.startsWith(THREAD_NAME)));
    }

    @Test
    public void no_transition_is_refused_on_start()
    {
        FlowElement splitter = splitter(invoker, Map.of());
        Assert.assertThrows(InvalidFlowException.class, () -> invoker.start("module", "flow", splitter));
        Assert.assertTrue(splitThreads().isEmpty());
    }

    @Test
    public void failed_split_fails_the_event_with_its_exception()
    {
        FlowElement splitter = splitter(FlowElement.SUBFLOW_TRANSITION_NAME, producer("failing", payload -> {
            throw new UnsupportedOperationException("test");
        }));
        invoker.start("module", "flow", splitter);
        Assert.assertThrows(UnsupportedOperationException.class, () -> invoke(splitter, "one", "two"));
    }

    private void invoke(FlowElement splitter, Object... payloads)
    {
        splitter.getFlowElementInvoker().invoke(List.of(), "module", "flow", new DefaultFlowInvocationContext(),
            new FlowEventFactory().newEvent("id", List.of(payloads)), splitter);
    }

    private FlowElement splitter(String transitionName, FlowElement transition)
    {
        return splitter(invoker, Map.of(transitionName, transition));
    }

    private FlowElement splitter(ConcurrentSplitterFlowElementInvoker invoker, Map<String, FlowElement> transitions)
    {
        Splitter<List<Object>, Object> splitter = payloads -> payloads;
        return new FlowElementImpl("splitter", splitter, invoker, new HashMap<>(transitions));
    }

    private static FlowElement producer(String name, Producer<Object> producer)
    {
        // a producer that accepts any object is given the event rather than its payload
        Producer<Object> payloadProducer = event -> producer.invoke(event instanceof FlowEvent flowEvent ? flowEvent.getPayload() : event);
        return new FlowElementImpl(name, payloadProducer, new ProducerFlowElementInvoker());
    }

    /** a component which waits until the given number of splits have reached it */
    private FlowElement awaitOthers(int splits)
    {
        CountDownLatch latch = new CountDownLatch(splits);
        return producer("awaitOthers", payload -> {
            latch.countDown();
            try
            {
                Assert.assertTrue("splits are not concurrent", latch.await(20, TimeUnit.SECONDS));
            }
            catch(InterruptedException e)
            {
                throw new RuntimeException(e);
            }
        });
    }

    private Set<Thread> splitThreads()
    {
        Set<Thread> threads = new java.util.HashSet<>();
        for(Thread thread:Thread.getAllStackTraces().keySet())
        {
            if(thread.getName().startsWith(THREAD_NAME))
            {
                threads.add(thread);
            }
        }
        return threads;
    }

    private void assertNoSplitThreads() throws InterruptedException
    {
        for(Thread thread:splitThreads())
        {
            thread.join(5000);
        }
        Assert.assertTrue(splitThreads().toString(), splitThreads().isEmpty());
    }
}
