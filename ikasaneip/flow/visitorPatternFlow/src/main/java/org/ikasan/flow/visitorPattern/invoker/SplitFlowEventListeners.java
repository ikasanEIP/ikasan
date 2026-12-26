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

import org.ikasan.spec.flow.DeferrableFlowEventListener;
import org.ikasan.spec.flow.FlowElement;
import org.ikasan.spec.flow.FlowEvent;
import org.ikasan.spec.flow.FlowEventListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.function.Consumer;

/**
 * The listeners given to the splits of one event. The transactional work of those which are deferrable is handed over by
 * the splits and run by the thread that created this, which is the one with the event's transaction.
 *
 * Splits wait when there is too much work which has not been run, so that it does not build up in memory. The creating
 * thread must therefore keep running it until the splits are done, and always close this.
 *
 * @author Ikasan Development Team
 */
class SplitFlowEventListeners implements AutoCloseable
{
    /** logger instance */
    private static final Logger logger = LoggerFactory.getLogger(SplitFlowEventListeners.class);

    private final Thread transactionThread = Thread.currentThread();
    private final Queue<Runnable> pendingWork = new ArrayDeque<>();
    private final int maxPendingWork;
    private final List<FlowEventListener> listeners;
    private boolean closed;

    /**
     * Constructor
     * @param flowEventListeners the listeners of the flow
     * @param maxPendingWork the most work to hold before splits wait for it to be run
     */
    SplitFlowEventListeners(List<FlowEventListener> flowEventListeners, int maxPendingWork)
    {
        this.maxPendingWork = Math.max(1, maxPendingWork);
        this.listeners = defer(flowEventListeners);
    }

    /**
     * @return the listeners to call on the split threads
     */
    List<FlowEventListener> getListeners()
    {
        return this.listeners;
    }

    /**
     * Run the work handed over so far.
     */
    void runPendingWork()
    {
        for(Runnable work = poll(); work != null; work = poll())
        {
            run(work);
        }
    }

    /**
     * Run the work handed over so far, waiting for some if there is none.
     * @param timeoutMillis the longest to wait
     */
    void awaitAndRunPendingWork(long timeoutMillis) throws InterruptedException
    {
        synchronized(this.pendingWork)
        {
            if(this.pendingWork.isEmpty())
            {
                this.pendingWork.wait(timeoutMillis);
            }
        }
        runPendingWork();
    }

    /**
     * Run what has been handed over and ignore anything from splits that are still running.
     */
    @Override
    public void close()
    {
        synchronized(this.pendingWork)
        {
            this.closed = true;
            this.pendingWork.notifyAll();
        }
        runPendingWork();
    }

    private Runnable poll()
    {
        synchronized(this.pendingWork)
        {
            Runnable work = this.pendingWork.poll();
            if(work != null)
            {
                this.pendingWork.notifyAll();
            }
            return work;
        }
    }

    private void handOver(Runnable work)
    {
        if(Thread.currentThread() == this.transactionThread)
        {
            // the provided executor service runs splits on the calling thread
            run(work);
            return;
        }

        synchronized(this.pendingWork)
        {
            while(!this.closed && this.pendingWork.size() >= this.maxPendingWork)
            {
                try
                {
                    this.pendingWork.wait();
                }
                catch(InterruptedException e)
                {
                    // the split is being cancelled
                    Thread.currentThread().interrupt();
                    return;
                }
            }

            if(!this.closed)
            {
                this.pendingWork.add(work);
                this.pendingWork.notifyAll();
            }
        }
    }

    private void run(Runnable work)
    {
        try
        {
            work.run();
        }
        catch(Throwable t)
        {
            // as for any other listener failure
            logger.error("flowEventListener work for a split caught throwable, exception is[" + t + "]", t);
        }
    }

    private List<FlowEventListener> defer(List<FlowEventListener> flowEventListeners)
    {
        if(flowEventListeners == null || flowEventListeners.stream().noneMatch(DeferrableFlowEventListener.class::isInstance))
        {
            return flowEventListeners;
        }

        List<FlowEventListener> splitListeners = new ArrayList<>(flowEventListeners.size());
        for(FlowEventListener flowEventListener:flowEventListeners)
        {
            splitListeners.add(flowEventListener instanceof DeferrableFlowEventListener deferrable
                ? new DeferringListener(deferrable, this::handOver) : flowEventListener);
        }
        return splitListeners;
    }

    /**
     * Calls a deferrable listener. It is not itself deferrable, so a concurrent splitter within the sub-flow also hands
     * over to the thread with the transaction, rather than to the split thread it is on.
     */
    private record DeferringListener(DeferrableFlowEventListener listener, Consumer<Runnable> transactionalWork) implements FlowEventListener
    {
        @Override
        public void beforeFlowElement(String moduleName, String flowName, FlowElement flowElement, FlowEvent event)
        {
            listener.beforeFlowElement(moduleName, flowName, flowElement, event, transactionalWork);
        }

        @Override
        public void afterFlowElement(String moduleName, String flowName, FlowElement flowElement, FlowEvent event)
        {
            listener.afterFlowElement(moduleName, flowName, flowElement, event, transactionalWork);
        }
    }
}
