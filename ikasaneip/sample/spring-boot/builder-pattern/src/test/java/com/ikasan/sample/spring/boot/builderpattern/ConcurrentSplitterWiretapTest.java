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

import org.ikasan.builder.BuilderFactory;
import org.ikasan.builder.OnException;
import org.ikasan.flow.event.FlowEventFactory;
import org.ikasan.spec.component.endpoint.Consumer;
import org.ikasan.spec.component.endpoint.Producer;
import org.ikasan.spec.component.splitting.Splitter;
import org.ikasan.spec.event.EventFactory;
import org.ikasan.spec.event.EventListener;
import org.ikasan.spec.event.ForceTransactionRollbackException;
import org.ikasan.spec.flow.Flow;
import org.ikasan.spec.trigger.TriggerRelationship;
import org.ikasan.trigger.model.TriggerImpl;
import org.ikasan.wiretap.listener.JobAwareFlowEventListener;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

/**
 * Tests that wiretaps on the sub-flow of a concurrent splitter are committed and rolled back with the event.
 *
 * @author Ikasan Development Team
 */
@RunWith(SpringRunner.class)
@SpringBootTest(classes = {MyApplication.class},
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class ConcurrentSplitterWiretapTest
{
    private static final String MODULE = "sample-builder-pattern";
    private static final int SPLITS = 10;

    /** as datasource.max.pool.size */
    private static final int POOL_SIZE = 8;

    @Autowired
    private BuilderFactory builderFactory;

    @Autowired
    private JobAwareFlowEventListener wiretapListener;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    @Qualifier("ikasan.ds")
    private DataSource dataSource;

    /** the connection pool of the wiretaps */
    @Autowired
    @Qualifier("ikasan.xads")
    private DataSource xaDataSource;

    private final List<Flow> flows = new ArrayList<>();

    private volatile RuntimeException subFlowFailure;
    private volatile RuntimeException mainFlowFailure;

    @Before
    public void setup()
    {
        new JdbcTemplate(dataSource).update("delete from IkasanWiretap");
    }

    @After
    public void teardown()
    {
        flows.forEach(Flow::stop);
        wiretapListener.getTriggers().forEach(trigger -> wiretapListener.deleteDynamicTrigger(trigger.getId()));
    }

    @Test
    public void committed_with_the_event_and_not_before()
    {
        TestConsumer consumer = startFlow("commit");
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            consumer.invoke("id");
            assertEquals("not visible outside the transaction", 0, wiretapsSeenByAnotherThread());
        });
        assertEquals(SPLITS * 2, wiretaps());
    }

    @Test
    public void rolled_back_with_the_event_when_the_main_flow_fails_and_written_once_by_the_retry()
    {
        TestConsumer consumer = startFlow("retry");
        mainFlowFailure = new RetryException();
        assertThrows(ForceTransactionRollbackException.class, () -> inTransaction(consumer, "id"));
        assertEquals(0, wiretaps());

        // retry now rather than wait for the recovery
        mainFlowFailure = null;
        flows.get(0).stop();
        flows.get(0).start();
        inTransaction(consumer, "id");
        assertEquals(SPLITS * 2, wiretaps());
    }

    @Test
    public void rolled_back_with_the_event_when_it_is_excluded()
    {
        TestConsumer consumer = startFlow("exclude");
        subFlowFailure = new ExcludeException();
        assertThrows(ForceTransactionRollbackException.class, () -> inTransaction(consumer, "id"));
        assertEquals(0, wiretaps());

        // the event is given again and parked
        inTransaction(consumer, "id");
        assertEquals(0, wiretaps());
    }

    @Test
    public void committed_with_the_event_when_a_main_flow_failure_is_ignored()
    {
        TestConsumer consumer = startFlow("ignore");
        mainFlowFailure = new IgnoreException();
        inTransaction(consumer, "id");
        assertEquals(SPLITS * 2, wiretaps());
    }

    @Test
    public void failure_to_save_rolls_back_the_event_as_for_wiretaps_on_the_main_flow()
    {
        // one character too many for the column, once it has 'before ' in front
        String tooLong = "x".repeat(122);
        TestConsumer mainFlow = startFlow("save failure in main flow", "splitProducer", tooLong, tooLong);
        assertThrows(UnexpectedRollbackException.class, () -> inTransaction(mainFlow, "id"));
        assertEquals(0, wiretaps());

        TestConsumer subFlow = startFlow("save failure in sub-flow", tooLong, "mainProducer", tooLong);
        assertThrows(UnexpectedRollbackException.class, () -> inTransaction(subFlow, "id"));
        assertEquals(0, wiretaps());
    }

    @Test(timeout = 60000)
    public void all_written_when_the_events_running_at_once_use_the_whole_connection_pool() throws Exception
    {
        List<TestConsumer> consumers = new ArrayList<>();
        for(int i = 0; i < POOL_SIZE; i++)
        {
            consumers.add(startFlow("pool" + i));
        }

        CyclicBarrier allHoldAConnection = new CyclicBarrier(POOL_SIZE);
        ExecutorService threads = Executors.newFixedThreadPool(POOL_SIZE);
        try
        {
            List<Future<?>> events = new ArrayList<>();
            for(TestConsumer consumer:consumers)
            {
                events.add(threads.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    try
                    {
                        new JdbcTemplate(xaDataSource).queryForObject("select 1", Integer.class);
                        allHoldAConnection.await(20, TimeUnit.SECONDS);
                    }
                    catch(Exception e)
                    {
                        throw new RuntimeException(e);
                    }
                    consumer.invoke("id");
                })));
            }
            for(Future<?> event:events)
            {
                event.get(40, TimeUnit.SECONDS);
            }
        }
        finally
        {
            threads.shutdownNow();
        }
        assertEquals(POOL_SIZE * SPLITS * 2, wiretaps());
    }

    private void inTransaction(TestConsumer consumer, String identifier)
    {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> consumer.invoke(identifier));
    }

    private int wiretaps()
    {
        return new JdbcTemplate(dataSource).queryForObject("select count(*) from IkasanWiretap", Integer.class);
    }

    private int wiretapsSeenByAnotherThread()
    {
        try(ExecutorService thread = Executors.newSingleThreadExecutor())
        {
            return thread.submit(this::wiretaps).get(30, TimeUnit.SECONDS);
        }
        catch(Exception e)
        {
            throw new RuntimeException(e);
        }
    }

    private TestConsumer startFlow(String name)
    {
        return startFlow(name, "splitProducer", "mainProducer", "splitProducer");
    }

    /** start a flow with wiretaps before and after the given component */
    private TestConsumer startFlow(String name, String splitProducerName, String mainProducerName, String wiretapped)
    {
        TestConsumer consumer = new TestConsumer();
        Splitter<Object, String> splitter = payload -> java.util.stream.IntStream.range(0, SPLITS).mapToObj(String::valueOf).toList();
        Producer<Object> splitProducer = payload -> failWith(subFlowFailure);
        Producer<Object> mainProducer = payload -> failWith(mainFlowFailure);

        Flow flow = builderFactory.getModuleBuilder(MODULE).getFlowBuilder(name)
            .withExceptionResolver(builderFactory.getExceptionResolverBuilder()
                .addExceptionToAction(RetryException.class, OnException.retryIndefinitely(3600000))
                .addExceptionToAction(ExcludeException.class, OnException.excludeEvent())
                .addExceptionToAction(IgnoreException.class, OnException.ignoreException()).build())
            .consumer("consumer", consumer)
            .concurrentSplitter("splitter", splitter,
                org.ikasan.builder.invoker.Configuration.concurrentSplitterInvoker().setConcurrentThreads(3).withSendSplitsAsSinglePayload(true),
                builderFactory.getRouteBuilder().producer(splitProducerName, splitProducer))
            .producer(mainProducerName, mainProducer).build();

        for(TriggerRelationship relationship:List.of(TriggerRelationship.BEFORE, TriggerRelationship.AFTER))
        {
            wiretapListener.addDynamicTrigger(new TriggerImpl(MODULE, name, relationship.getDescription(), "wiretapJob",
                wiretapped, new HashMap<>(Map.of("timeToLive", "100"))));
        }
        flow.start();
        assertEquals("running", flow.getState());
        flows.add(flow);
        return consumer;
    }

    private static void failWith(RuntimeException failure)
    {
        if(failure != null)
        {
            throw failure;
        }
    }

    public static class RetryException extends RuntimeException {}
    public static class ExcludeException extends RuntimeException {}
    public static class IgnoreException extends RuntimeException {}

    /** gives the flow an event when told to, on the calling thread */
    private static class TestConsumer implements Consumer<EventListener<Object>, EventFactory<Object>>
    {
        private EventListener<Object> eventListener;
        private boolean running;

        void invoke(String identifier)
        {
            eventListener.invoke((Object)new FlowEventFactory().newEvent(identifier, "payload"));
        }

        @Override
        public void setListener(EventListener<Object> eventListener)
        {
            this.eventListener = eventListener;
        }

        @Override
        public void setEventFactory(EventFactory<Object> eventFactory)
        {
        }

        @Override
        public EventFactory<Object> getEventFactory()
        {
            return null;
        }

        @Override
        public void start()
        {
            running = true;
        }

        @Override
        public boolean isRunning()
        {
            return running;
        }

        @Override
        public void stop()
        {
            running = false;
        }
    }
}
