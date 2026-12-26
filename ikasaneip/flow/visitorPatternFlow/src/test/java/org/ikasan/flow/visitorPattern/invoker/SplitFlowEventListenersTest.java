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
import org.ikasan.spec.component.endpoint.Producer;
import org.ikasan.spec.component.splitting.Splitter;
import org.ikasan.spec.flow.DeferrableFlowEventListener;
import org.ikasan.spec.flow.FlowElement;
import org.ikasan.spec.flow.FlowEvent;
import org.ikasan.spec.flow.FlowEventListener;
import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Tests that the transactional work of listeners on a concurrent splitter's sub-flow is done by the thread of the event.
 *
 * @author Ikasan Development Team
 */
public class SplitFlowEventListenersTest
{
    private final RecordingListener listener = new RecordingListener();

    @Test(timeout = 60000)
    public void work_is_captured_on_the_split_threads_and_run_on_the_event_thread()
    {
        invoke(3, List.of(listener), producer(payload -> {}), 50);

        Assert.assertEquals(100, listener.saved.size());
        Assert.assertEquals(List.of(Thread.currentThread()), listener.savedBy.stream().distinct().toList());
        Assert.assertFalse(listener.capturedBy.contains(Thread.currentThread()));
    }

    @Test(timeout = 60000)
    public void work_is_run_while_the_splits_are_still_running()
    {
        CountDownLatch saved = new CountDownLatch(1);
        listener.onSave = saved::countDown;
        // the split only completes once its 'before' has been saved
        invoke(1, List.of(listener), producer(payload -> await(saved)), 1);
        Assert.assertEquals(2, listener.saved.size());
    }

    @Test(timeout = 60000)
    public void work_captured_before_a_split_fails_is_run_and_the_event_fails()
    {
        FlowElement<?> failing = producer(payload -> { throw new UnsupportedOperationException("test"); });
        Assert.assertThrows(UnsupportedOperationException.class, () -> invoke(1, List.of(listener), failing, 1));
        Assert.assertEquals(List.of("before 0"), listener.saved);
    }

    @Test(timeout = 60000)
    public void nested_concurrent_splitter_hands_over_to_the_event_thread()
    {
        ConcurrentSplitterFlowElementInvoker nested = new ConcurrentSplitterFlowElementInvoker();
        nested.getConfiguration().setConcurrentThreads(2);
        Splitter<Object, Object> splitter = payload -> List.of(payload + "a", payload + "b", payload + "c");
        FlowElement nestedElement = new FlowElementImpl("nested", splitter, nested,
            new HashMap<>(Map.of(FlowElement.SUBFLOW_TRANSITION_NAME, producer(payload -> {}))));
        nested.start("module", "flow", nestedElement);
        try
        {
            invokeFrom(new ConcurrentSplitterFlowElementInvoker(), 2, List.of(listener), nestedElement, 10);
        }
        finally
        {
            nested.stop();
        }

        Assert.assertEquals(60, listener.saved.stream().filter(saved -> saved.matches(".*[abc]") && !saved.startsWith("nested")).count());
        Assert.assertEquals(List.of(Thread.currentThread()), listener.savedBy.stream().distinct().toList());
    }

    @Test(timeout = 60000)
    public void other_listeners_are_called_as_before()
    {
        List<Thread> calledBy = Collections.synchronizedList(new ArrayList<>());
        FlowEventListener other = new FlowEventListener()
        {
            @Override
            public void beforeFlowElement(String moduleName, String flowName, FlowElement flowElement, FlowEvent event)
            {
                if(flowElement.getComponentName().equals("producer"))
                {
                    calledBy.add(Thread.currentThread());
                }
            }

            @Override
            public void afterFlowElement(String moduleName, String flowName, FlowElement flowElement, FlowEvent event)
            {
            }
        };

        invoke(2, List.of(other, listener), producer(payload -> {}), 5);
        Assert.assertEquals(5, calledBy.size());
        Assert.assertFalse(calledBy.contains(Thread.currentThread()));
        Assert.assertEquals(10, listener.saved.size());
    }

    @Test(timeout = 60000)
    public void failure_of_the_work_is_logged_only()
    {
        listener.onSave = () -> { throw new IllegalStateException("test"); };
        invoke(2, List.of(listener), producer(payload -> {}), 5);
        Assert.assertTrue(listener.saved.isEmpty());
    }

    @Test(timeout = 60000)
    public void splits_run_by_the_event_thread_do_not_wait_for_themselves()
    {
        ConcurrentSplitterFlowElementInvoker invoker =
            new ConcurrentSplitterFlowElementInvoker(com.google.common.util.concurrent.MoreExecutors.newDirectExecutorService());
        invokeFrom(invoker, 1, List.of(listener), producer(payload -> {}), 10);
        Assert.assertEquals(20, listener.saved.size());
    }

    @Test(timeout = 60000)
    public void splits_wait_when_too_much_work_is_pending_and_close_releases_them() throws Exception
    {
        ExecutorService split = Executors.newSingleThreadExecutor();
        try
        {
            SplitFlowEventListeners listeners = new SplitFlowEventListeners(List.of(listener), 2);
            AtomicInteger handedOver = new AtomicInteger();
            var splits = split.submit(() -> {
                for(int i = 0; i < 5; i++)
                {
                    listeners.getListeners().get(0).beforeFlowElement("module", "flow", producer(payload -> {}), event(i));
                    handedOver.incrementAndGet();
                }
            });

            Assert.assertThrows(java.util.concurrent.TimeoutException.class, () -> splits.get(300, TimeUnit.MILLISECONDS));
            Assert.assertEquals(2, handedOver.get());

            listeners.close();
            splits.get(10, TimeUnit.SECONDS);
            Assert.assertEquals("only what was taken before the close", List.of("before 0", "before 1"), listener.saved);
        }
        finally
        {
            split.shutdownNow();
        }
    }

    @Test(timeout = 60000)
    public void stop_releases_a_split_which_waits_to_hand_over() throws Exception
    {
        ConcurrentSplitterFlowElementInvoker invoker = new ConcurrentSplitterFlowElementInvoker();
        CountDownLatch saving = new CountDownLatch(1);
        CountDownLatch stopped = new CountDownLatch(1);
        listener.onSave = () -> {
            saving.countDown();
            await(stopped);
        };
        ExecutorService event = Executors.newSingleThreadExecutor();
        try
        {
            var invocation = event.submit(() -> invokeFrom(invoker, 1, List.of(listener), producer(payload -> {}), 20));
            await(saving);
            // the event thread is stuck saving, so the split fills up the pending work and has to be interrupted
            invoker.stop();
            stopped.countDown();
            Assert.assertThrows(ExecutionException.class, () -> invocation.get(10, TimeUnit.SECONDS));
        }
        finally
        {
            event.shutdownNow();
        }
    }

    private void invoke(int threads, List<FlowEventListener> listeners, FlowElement<?> subFlow, int splits)
    {
        invokeFrom(new ConcurrentSplitterFlowElementInvoker(), threads, listeners, subFlow, splits);
    }

    private void invokeFrom(ConcurrentSplitterFlowElementInvoker invoker, int threads, List<FlowEventListener> listeners, FlowElement<?> subFlow, int splits)
    {
        List<Object> payloads = new ArrayList<>();
        for(int i = 0; i < splits; i++)
        {
            payloads.add(String.valueOf(i));
        }
        Splitter<List<Object>, Object> splitter = list -> list;
        FlowElement element = new FlowElementImpl("splitter", splitter, invoker, new HashMap<>(Map.of(FlowElement.SUBFLOW_TRANSITION_NAME, subFlow)));
        invoker.getConfiguration().setConcurrentThreads(threads);
        invoker.start("module", "flow", element);
        try
        {
            invoker.invoke(listeners, "module", "flow", new DefaultFlowInvocationContext(), event(payloads), element);
        }
        finally
        {
            invoker.stop();
        }
    }

    private static FlowEvent<?, ?> event(Object payload)
    {
        return new FlowEventFactory().newEvent("id", payload);
    }

    private static FlowElement<?> producer(Producer<Object> producer)
    {
        return new FlowElementImpl("producer", producer, new ProducerFlowElementInvoker());
    }

    private static void await(CountDownLatch latch)
    {
        try
        {
            Assert.assertTrue(latch.await(30, TimeUnit.SECONDS));
        }
        catch(InterruptedException e)
        {
            throw new RuntimeException(e);
        }
    }

    /** records what is captured and saved for the elements after the splitter */
    private static class RecordingListener implements DeferrableFlowEventListener
    {
        final List<Thread> capturedBy = Collections.synchronizedList(new ArrayList<>());
        final List<Thread> savedBy = Collections.synchronizedList(new ArrayList<>());
        final List<String> saved = Collections.synchronizedList(new ArrayList<>());
        volatile Runnable onSave = () -> {};

        @Override
        public void beforeFlowElement(String moduleName, String flowName, FlowElement flowElement, FlowEvent event)
        {
        }

        @Override
        public void afterFlowElement(String moduleName, String flowName, FlowElement flowElement, FlowEvent event)
        {
        }

        @Override
        public void beforeFlowElement(String moduleName, String flowName, FlowElement flowElement, FlowEvent event, Consumer<Runnable> transactionalWork)
        {
            capture("before", flowElement, event, transactionalWork);
        }

        @Override
        public void afterFlowElement(String moduleName, String flowName, FlowElement flowElement, FlowEvent event, Consumer<Runnable> transactionalWork)
        {
            capture("after", flowElement, event, transactionalWork);
        }

        private void capture(String location, FlowElement flowElement, FlowEvent event, Consumer<Runnable> transactionalWork)
        {
            capturedBy.add(Thread.currentThread());
            String text = (flowElement.getComponentName().equals("nested") ? "nested " : "") + location + " " + event.getPayload();
            transactionalWork.accept(() -> {
                onSave.run();
                savedBy.add(Thread.currentThread());
                saved.add(text);
            });
        }
    }
}
