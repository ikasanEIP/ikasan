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
package org.ikasan.recovery;

import org.hamcrest.core.IsInstanceOf;
import org.ikasan.exceptionResolver.ExceptionGroup;
import org.ikasan.exceptionResolver.MatchingExceptionResolver;
import org.ikasan.exceptionResolver.action.RetryAction;
import org.ikasan.exceptionResolver.matcher.MatcherBasedExceptionGroup;
import org.ikasan.scheduler.CachingScheduledJobFactory;
import org.ikasan.scheduler.SchedulerFactory;
import org.ikasan.spec.error.reporting.ErrorReportingService;
import org.ikasan.spec.flow.Flow;
import org.jmock.Expectations;
import org.jmock.Mockery;
import org.jmock.lib.concurrent.Synchroniser;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.quartz.Scheduler;
import org.quartz.impl.matchers.GroupMatcher;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * IKASAN-2833 - a successful restart must not cancel a recovery that was started (by another thread) whilst
 * the flow was being restarted.
 *
 * Mirrors VisitingInvokerFlow.startFlowDueToRecoveryAttempt(): the consumer is started (which, for a scheduled
 * consumer, fires an immediate recovery callback on a Quartz worker thread) and then cancelAll() is called for start
 * based recovery. Here that callback fails before cancelAll() runs.
 */
public class ScheduledRecoveryManagerRestartRaceTest
{
    private static final String FLOW = "raceFlow";
    private static final String MODULE = "raceModule";
    private static final String COMPONENT = "consumer";

    private final Mockery mockery = new Mockery() {{ setThreadingPolicy(new Synchroniser()); }};

    private final ErrorReportingService errorReportingService = mockery.mock(ErrorReportingService.class);

    private Scheduler scheduler;

    private ScheduledRecoveryManager<String> recoveryManager;

    /** set to true to simulate the consumer's recovery callback failing during the restart */
    private boolean failConcurrentlyDuringRestart;

    @Before
    public void setUp() throws Exception
    {
        mockery.checking(new Expectations() {{
            allowing(errorReportingService).notify(with(any(String.class)), with(any(Throwable.class)), with(any(String.class)));
        }});

        scheduler = SchedulerFactory.getInstance().getScheduler();
        recoveryManager = new ScheduledRecoveryManager<>(scheduler, CachingScheduledJobFactory.getInstance(), FLOW, MODULE);
        recoveryManager.setErrorReportingService(errorReportingService);
        recoveryManager.setFlow(flow());

        // long delay so the recovery job never fires by itself - the test drives execute() directly
        RetryAction retryAction = new RetryAction(60000L, -1);
        List<ExceptionGroup> groups = List.of(new MatcherBasedExceptionGroup(
            new IsInstanceOf(Exception.class), Exception.class, retryAction));
        recoveryManager.setResolver(new MatchingExceptionResolver(groups));
    }

    @After
    public void tearDown()
    {
        recoveryManager.cancelAll();
    }

    @Test
    public void test_successful_restart_cancels_start_based_recovery() throws Exception
    {
        startBasedRecovery();

        failConcurrentlyDuringRestart = false;
        recoveryManager.execute(null);

        Assert.assertFalse("restart succeeded so recovery should be cancelled", recoveryManager.isRecovering());
        Assert.assertEquals(0, recoveryJobCount());
    }

    @Test
    public void test_restart_does_not_cancel_recovery_started_by_concurrent_failure() throws Exception
    {
        startBasedRecovery();

        failConcurrentlyDuringRestart = true;
        recoveryManager.execute(null);

        Assert.assertTrue("a failure during restart must keep the flow in recovery", recoveryManager.isRecovering());
        Assert.assertEquals(2, recoveryManager.recoveryAttempts);
        Assert.assertEquals("recovery job must still be scheduled", 1, recoveryJobCount());
    }

    private void startBasedRecovery()
    {
        try
        {
            recoveryManager.recoverOnStart(COMPONENT, new Exception("failed to start"));
            Assert.fail("expected rollback");
        }
        catch(RuntimeException expected)
        {
            // ForceTransactionRollbackException
        }
        Assert.assertTrue(recoveryManager.isRecovering());
        Assert.assertTrue(recoveryManager.isFlowStartBasedRecovery());
    }

    /** a Flow that behaves like VisitingInvokerFlow for the recovery manager callbacks */
    private Flow flow()
    {
        return (Flow) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{Flow.class}, (proxy, method, args) ->
        {
            switch (method.getName())
            {
                case "isMultiThreadedCapable":
                    return false;
                case "startFlowDueToRecoveryAttempt":
                    if(failConcurrentlyDuringRestart)
                    {
                        // the consumer's immediate recovery callback fails on a scheduler worker thread
                        AtomicReference<Throwable> thrown = new AtomicReference<>();
                        Thread callback = new Thread(() -> {
                            try
                            {
                                recoveryManager.recover(COMPONENT, new Exception("callback failed"), true);
                            }
                            catch(Throwable t)
                            {
                                thrown.set(t);
                            }
                        });
                        callback.start();
                        callback.join();
                        Assert.assertNotNull("recovery should have forced a rollback", thrown.get());
                    }
                    if(recoveryManager.isFlowStartBasedRecovery())
                    {
                        recoveryManager.cancelAll();
                    }
                    return null;
                case "toString":
                    return "StubbedFlow";
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
            }
        });
    }

    private int recoveryJobCount()
    {
        try
        {
            return (int) scheduler.getJobKeys(GroupMatcher.anyGroup()).stream()
                .filter(key -> key.getName().startsWith(ScheduledRecoveryManager.RECOVERY_JOB_NAME + FLOW))
                .count();
        }
        catch(Exception e)
        {
            throw new RuntimeException(e);
        }
    }
}
