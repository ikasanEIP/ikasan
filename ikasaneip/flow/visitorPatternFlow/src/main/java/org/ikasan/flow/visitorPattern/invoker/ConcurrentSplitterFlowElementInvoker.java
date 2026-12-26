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

import com.google.common.util.concurrent.*;
import org.slf4j.Logger; import org.slf4j.LoggerFactory;
import org.ikasan.flow.event.FlowEventFactory;
import org.ikasan.flow.visitorPattern.DefaultFlowInvocationContext;
import org.ikasan.flow.visitorPattern.InvalidFlowException;
import org.ikasan.spec.component.splitting.Splitter;
import org.ikasan.spec.component.splitting.SplitterException;
import org.ikasan.spec.flow.*;
import org.ikasan.spec.management.ManagedService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A default implementation of the FlowElementInvoker for a concurrent splitter
 *
 * This invokes a subFlow concurrently, using an ExecutorService, for each element of the resulting split,
 * then continues with the main flow in the current thread.
 *
 * The subFlow and the main flow are the 'subFlow' and 'default' transitions of the flow element. With only a 'subFlow'
 * transition the flow ends once all the splits have been through the subFlow. With only a 'default' transition
 * everything after the splitter is the subFlow.
 *
 * The threads are created when the flow starts and released when it stops.
 *
 * @author Ikasan Development Team
 */
@SuppressWarnings("unchecked")
public class ConcurrentSplitterFlowElementInvoker extends AbstractFlowElementInvoker<ConcurrentSplitterInvokerConfiguration>
    implements FlowElementInvoker<Splitter>, ManagedFlowElementInvoker, ManagedService
{
    /** logger instance */
    private static Logger logger = LoggerFactory.getLogger(ConcurrentSplitterFlowElementInvoker.class);

    /** seconds to wait for running splits to complete when stopping, before interrupting them */
    private static final long STOP_TIMEOUT_SECONDS = 10;

    /** executor service for thread dispatching, null unless started */
    private volatile ListeningExecutorService executorService;

    /** the executor service was provided, so it is not started and stopped by this invoker */
    private final boolean providedExecutorService;

    /** number of threads the started executor service was created with */
    private int startedThreads;

    /** does this component require the full flowEvent or just the payload */
    Boolean requiresFullEventForInvocation;

    /** handle to any exceptions called back from the future task */
    volatile Throwable callbackException;

    /** handle to the failed tasks flow invocation context */
    FlowInvocationContext failedTaskFlowInvocationContext;

    /**
     * Constructor for an invoker which creates its threads, as many as configured, when the flow starts and
     * releases them when the flow stops.
     */
    public ConcurrentSplitterFlowElementInvoker()
    {
        super( new ConcurrentSplitterInvokerConfiguration() );
        this.providedExecutorService = false;
    }

    /**
     * Constructor for an invoker using the given threads. These are kept when the flow stops, are only released when
     * the module is shut down, and ignore the configured number of threads.
     *
     * @param executorService the ExecutorService used to invoke the subFlow component(s)
     * @deprecated use {@link #ConcurrentSplitterFlowElementInvoker()} so that the threads are managed with the flow
     */
    @Deprecated
    public ConcurrentSplitterFlowElementInvoker(ExecutorService executorService)
    {
        super( new ConcurrentSplitterInvokerConfiguration() );
        if(executorService == null)
        {
            throw new IllegalArgumentException("executorService cannot be 'null'");
        }
        this.executorService = MoreExecutors.listeningDecorator(executorService);
        this.providedExecutorService = true;
    }

    @Override
    public synchronized void start(String moduleName, String flowName, FlowElement<?> flowElement)
    {
        validateTransitions(flowElement);
        if(this.providedExecutorService)
        {
            return;
        }

        int concurrentThreads = this.configuration.getConcurrentThreads();
        if(concurrentThreads < 1)
        {
            throw new IllegalArgumentException("FlowElement [" + flowElement.getComponentName()
                + "] contains a concurrent Splitter which requires at least 1 concurrent thread, but is configured with ["
                + concurrentThreads + "]");
        }

        if(this.executorService != null)
        {
            if(this.startedThreads == concurrentThreads)
            {
                // already started, this is a restart of the flow by a recovery
                return;
            }
            stop();
        }

        String threadName = moduleName + "-" + flowName + "-" + flowElement.getComponentName() + "-split-";
        AtomicInteger threadNumber = new AtomicInteger();
        this.executorService = MoreExecutors.listeningDecorator( Executors.newFixedThreadPool(concurrentThreads,
            runnable -> new Thread(runnable, threadName + threadNumber.incrementAndGet())) );
        this.startedThreads = concurrentThreads;
        logger.info("Started [" + concurrentThreads + "] threads for concurrent Splitter [" + flowElement.getComponentName() + "]");
    }

    @Override
    public synchronized void stop()
    {
        if(this.providedExecutorService || this.executorService == null)
        {
            return;
        }

        ListeningExecutorService stoppingExecutorService = this.executorService;
        this.executorService = null;
        stoppingExecutorService.shutdown();
        try
        {
            if(!stoppingExecutorService.awaitTermination(STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            {
                logger.warn("Concurrent Splitter still has running splits after [" + STOP_TIMEOUT_SECONDS + "] seconds. Interrupting them.");
                cancelAll(stoppingExecutorService);
            }
        }
        catch(InterruptedException e)
        {
            cancelAll(stoppingExecutorService);
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Interrupt the running splits and cancel those not started, so that nothing is left waiting for them.
     * @param executorService
     */
    private void cancelAll(ExecutorService executorService)
    {
        for(Runnable notStarted:executorService.shutdownNow())
        {
            if(notStarted instanceof Future<?> future)
            {
                future.cancel(false);
            }
        }
    }

    /**
     * Ensure there is something downstream of the splitter.
     * @param flowElement
     */
    private void validateTransitions(FlowElement<?> flowElement)
    {
        if(getSubFlowTransition(flowElement) == null && getDefaultTransition(flowElement) == null)
        {
            throw new InvalidFlowException("FlowElement [" + flowElement.getComponentName() + "] contains a concurrent Splitter, but it has no 'subFlow' or 'default' transition! "
                + "concurrent Splitter should never be the last component in a flow");
        }
    }

    @Override
    public String getInvokerType()
    {
        return FlowElementInvoker.SPLITTER;
    }

    @Override
    public FlowElement invoke(List<FlowEventListener> flowEventListeners, String moduleName, String flowName, final FlowInvocationContext flowInvocationContext, FlowEvent flowEvent, FlowElement<Splitter> flowElement)
    {

        ListeningExecutorService executorService = this.executorService;
        if(executorService == null)
        {
            throw new IllegalStateException("FlowElement [" + flowElement.getComponentName() + "] contains a concurrent Splitter which has not been started. "
                + "It is started and stopped with the flow.");
        }

        notifyListenersBeforeElement(flowEventListeners, moduleName, flowName, flowEvent, flowElement);
        FlowElementInvocation<Object,?> flowElementInvocation = beginFlowElementInvocation(flowInvocationContext, flowElement, flowEvent);

        validateTransitions(flowElement);
        FlowElement nextSubFlowElement = getSubFlowTransition(flowElement);
        FlowElement nextMainFlowElement = getDefaultTransition(flowElement);
        if (nextSubFlowElement == null)
        {
            // everything after the splitter is invoked concurrently for each split, so there is nothing to continue with
            nextSubFlowElement = nextMainFlowElement;
            nextMainFlowElement = null;
        }

        Splitter splitter = flowElement.getFlowComponent();
        List payloads;
        setInvocationOnComponent(flowElementInvocation, splitter);

        notifyFlowInvocationContextListenersSnapEvent(flowElement, flowEvent);

        // we must unset the context whatever happens, so try/finally
        try
        {
            if (requiresFullEventForInvocation == null)
            {
                try
                {
                    // try with flowEvent and if successful mark this component
                    payloads = splitter.split(flowEvent);
                    requiresFullEventForInvocation = Boolean.TRUE;
                }
                catch (ClassCastException e)
                {
                    payloads = splitter.split(flowEvent.getPayload());
                    requiresFullEventForInvocation = Boolean.FALSE;
                }
            }
            else
            {
                if (requiresFullEventForInvocation)
                {
                    payloads = splitter.split(flowEvent);
                }
                else
                {
                    payloads = splitter.split(flowEvent.getPayload());
                }
            }
        }
        finally
        {
            unsetInvocationOnComponent(flowElementInvocation, splitter);
            endFlowElementInvocation(flowElementInvocation, flowElement, flowEvent);
        }

        if (payloads == null || payloads.size() == 0)
        {
            throw new SplitterException("FlowElement [" + flowElement.getComponentName() + "] contains a ConcurrentSplitter. "
                    + "ConcurrentSplitter must return at least one payload.");
        }

        // initialise futures task stats
        AtomicInteger count = new AtomicInteger(0);
        callbackException = null;
        failedTaskFlowInvocationContext = null;

        List<ListenableFuture<SplitFlowElement>> futures = new ArrayList<>(payloads.size());
        final List<Object> subFlowPayloads = new ArrayList<>(payloads.size());
        SplitFlowCallback splitFlowCallback = new SplitFlowCallback(subFlowPayloads, flowInvocationContext, count);
        // the splits are not in the event's transaction, so this thread does the transactional work of their listeners
        try(SplitFlowEventListeners splitFlowEventListeners = new SplitFlowEventListeners(flowEventListeners, this.configuration.getConcurrentThreads()))
        {
            for (Object payload : payloads)
            {
                FlowEvent asyncFlowEvent;
                if(payload instanceof FlowEvent event)
                {
                    asyncFlowEvent =  new FlowEventFactory().newEvent(event.getIdentifier(), event.getPayload());
                }
                else
                {
                    asyncFlowEvent =  new FlowEventFactory().newEvent(flowEvent.getIdentifier(), payload);
                }
                notifyListenersAfterElement(flowEventListeners, moduleName, flowName, asyncFlowEvent, flowElement);

                FlowElement nextFlowElementInRoute = nextSubFlowElement;

                // TODO - replace new DefaultFlowInvocationContext with a factory method
                FlowInvocationContext asyncTaskFlowInvocationContext = new DefaultFlowInvocationContext();

                Callable<SplitFlowElement> asyncTask = newAsyncTask(nextFlowElementInRoute, splitFlowEventListeners.getListeners(), moduleName, flowName, asyncTaskFlowInvocationContext, asyncFlowEvent);
                final ListenableFuture<SplitFlowElement> listenableFuture = executorService.submit(asyncTask);
                futures.add(listenableFuture);
                // called back on the split's own thread, as by then the executor service may no longer accept tasks
                Futures.addCallback(listenableFuture, splitFlowCallback, MoreExecutors.directExecutor());

                if(callbackException != null)
                {
                    break;
                }
                splitFlowEventListeners.runPendingWork();
            }

            while( pendingCallback(payloads, count) )
            {
                try
                {
                    splitFlowEventListeners.awaitAndRunPendingWork(1);
                }
                catch(InterruptedException e)
                {
                    logger.warn("Wait for splits interrupted", e);
                }
            }
        }

        if(callbackException != null)
        {
            for(ListenableFuture future:futures)
            {
                try
                {
                    if(!future.isDone())
                    {
                        future.cancel(true);
                    }
                }
                catch(CancellationException e)
                {
                    logger.warn("Failed to cancel task", e);
                }
            }

            if(failedTaskFlowInvocationContext != null)
            {
                flowInvocationContext.combine(failedTaskFlowInvocationContext);
            }
            if(callbackException instanceof RuntimeException exception)
            {
                throw exception;
            }

            throw new SplitterException(callbackException);
        }

        if(nextMainFlowElement == null)
        {
            // all the splits have completed and there is no main flow to continue with
            return null;
        }

        // sub flow has now executed and returned the list of payloads, continue with main flow in thread

        if (subFlowPayloads.size() == 0)
        {
            throw new SplitterException("FlowElement [" + flowElement.getComponentName() + "] contains a ConcurrentSplitter. "
                    + "ConcurrentSplitter subFlow must return at least one payload.");
        }

        if(this.configuration.isSendSplitsAsSinglePayload())
        {
            flowEvent.setPayload(subFlowPayloads);
            notifyListenersAfterElement(flowEventListeners, moduleName, flowName, flowEvent, flowElement);

            FlowElement nextMainFlowElementInRoute = nextMainFlowElement;
            while (nextMainFlowElementInRoute != null)
            {
                notifyFlowInvocationContextListenersSnapEvent(nextMainFlowElementInRoute, flowEvent);
                nextMainFlowElementInRoute = nextMainFlowElementInRoute.getFlowElementInvoker().invoke(flowEventListeners, moduleName, flowName, flowInvocationContext, flowEvent, nextMainFlowElementInRoute);
            }
        }
        else
        {
            for (Object payload : subFlowPayloads)
            {
                if(payload instanceof FlowEvent event)
                {
                    flowEvent = event;
                }
                else
                {
                    flowEvent.setPayload(payload);
                }
                notifyListenersAfterElement(flowEventListeners, moduleName, flowName, flowEvent, flowElement);

                FlowElement nextMainFlowElementInRoute = nextMainFlowElement;
                while (nextMainFlowElementInRoute != null)
                {
                    notifyFlowInvocationContextListenersSnapEvent(nextMainFlowElementInRoute, flowEvent);
                    nextMainFlowElementInRoute = nextMainFlowElementInRoute.getFlowElementInvoker().invoke(flowEventListeners, moduleName, flowName, flowInvocationContext, flowEvent, nextMainFlowElementInRoute);
                }
            }
        }

        return null;

    }

    /**
     * Retrieves the subflow transition for this flowElement
     *
     * @param flowElement The flow element we want the transition for
     * @return subflow transition
     */
    FlowElement getSubFlowTransition(FlowElement flowElement)
    {
        return flowElement.getTransition(FlowElement.SUBFLOW_TRANSITION_NAME);
    }



    /**
     * Allows for easier testing
     * @param payloads
     * @return
     */
    protected boolean pendingCallback(List payloads, AtomicInteger count)
    {
        return count.get() < payloads.size() && callbackException == null;
    }

    /**
     * Factory method to aid testing.
     *
     * @param nextFlowElementInRoute
     * @param flowEventListeners
     * @param moduleName
     * @param flowName
     * @param flowInvocationContext
     * @param flowEvent
     * @return
     */
    protected SplitFlowElement newAsyncTask(FlowElement nextFlowElementInRoute, List<FlowEventListener> flowEventListeners, String moduleName, String flowName, FlowInvocationContext flowInvocationContext, FlowEvent flowEvent)
    {
        return new SplitFlowElement(nextFlowElementInRoute, flowEventListeners, moduleName, flowName, flowInvocationContext, flowEvent);
    }

    protected class SplitFlowCallback implements FutureCallback<SplitFlowElement>
    {
        protected List<Object> subFlowPayloads;
        protected FlowInvocationContext flowInvocationContext;
        protected AtomicInteger count;
        private final Object mutex = new Object();

        protected SplitFlowCallback(List<Object> subFlowPayloads, FlowInvocationContext flowInvocationContext, AtomicInteger count)
        {
            this.subFlowPayloads = subFlowPayloads;
            this.flowInvocationContext = flowInvocationContext;
            this.count = count;
        }

        public void onSuccess(SplitFlowElement splitFlowElement) {
            if(splitFlowElement == null)
            {
                onFailure(new InterruptedException("Concurrent split was interrupted before it completed"));
                return;
            }

            // we need to sync since the underlying Lists are not
            synchronized (mutex)
            {
                subFlowPayloads.add(splitFlowElement._flowEvent.getPayload());
                flowInvocationContext.combine(splitFlowElement._flowInvocationContext);
                count.addAndGet(1);
            }
        }

        public void onFailure(Throwable thrown) {
            synchronized (mutex) {
                if (callbackException == null) {
                    if (thrown instanceof SplitFlowElementException splitFlowElementException) {
                        callbackException = splitFlowElementException.getThrown();
                        failedTaskFlowInvocationContext = splitFlowElementException.getFlowInvocationContext();
                    } else {
                        callbackException = thrown;
                    }
                }
            }
        }
    }

    /**
     * Concurrent executions
     *
     */
    protected class SplitFlowElement implements Callable<SplitFlowElement>
    {
        FlowElement _nextFlowElementInRoute;
        List<FlowEventListener> _flowEventListeners;
        String _moduleName;
        String _flowName;
        FlowInvocationContext _flowInvocationContext;
        FlowEvent _flowEvent;

        public SplitFlowElement(FlowElement _nextFlowElementInRoute, List<FlowEventListener> _flowEventListeners, String _moduleName, String _flowName, FlowInvocationContext _flowInvocationContext, FlowEvent _flowEvent)
        {
            this._nextFlowElementInRoute = _nextFlowElementInRoute;
            if(_nextFlowElementInRoute == null)
            {
                throw new IllegalArgumentException("_nextFlowElementInRoute cannot be 'null'");
            }

            this._flowEventListeners = _flowEventListeners;
            if(_flowEventListeners == null)
            {
                throw new IllegalArgumentException("_flowEventListeners cannot be 'null'");
            }

            this._moduleName = _moduleName;
            if(_moduleName == null)
            {
                throw new IllegalArgumentException("_moduleName cannot be 'null'");
            }

            this._flowName = _flowName;
            if(_flowName == null)
            {
                throw new IllegalArgumentException("_flowName cannot be 'null'");
            }

            this._flowInvocationContext = _flowInvocationContext;
            if(_flowInvocationContext == null)
            {
                throw new IllegalArgumentException("_flowInvocationContext cannot be 'null'");
            }

            this._flowEvent = _flowEvent;
            if(_flowEvent == null)
            {
                throw new IllegalArgumentException("_flowEvent cannot be 'null'");
            }
        }

        @Override
        public SplitFlowElement call()
        {
            try
            {
                while (_nextFlowElementInRoute != null)
                {
                    _nextFlowElementInRoute = _nextFlowElementInRoute.getFlowElementInvoker().invoke(_flowEventListeners, _moduleName, _flowName, _flowInvocationContext, _flowEvent, _nextFlowElementInRoute);
                    if (Thread.currentThread().isInterrupted()) {
                        return null;
                    }
                }

                return this;
            }
            catch(Throwable t)
            {
                throw new SplitFlowElementException(t, _flowInvocationContext);
            }
        }
    }

    /**
     * Exception
     *
     */
    class SplitFlowElementException extends RuntimeException
    {
        FlowInvocationContext flowInvocationContext;
        Throwable thrown;

        public SplitFlowElementException(Throwable thrown, FlowInvocationContext flowInvocationContext)
        {
            this.thrown = thrown;
            this.flowInvocationContext = flowInvocationContext;
        }

        public FlowInvocationContext getFlowInvocationContext() {
            return flowInvocationContext;
        }

        public Throwable getThrown() {
            return thrown;
        }
    }

    @Override
    public void destroy()
    {
        if (this.providedExecutorService)
        {
            logger.info("ConcurrentSplitterFlowElement shutting down executorService");
            executorService.shutdown();
        }
        else
        {
            stop();
        }
    }

}