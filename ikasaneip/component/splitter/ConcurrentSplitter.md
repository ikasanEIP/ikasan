![IKASAN](../../developer/docs/quickstart-images/Ikasan-title-transparent.png)
# Concurrent Splitters

### Purpose

<img src="../../developer/docs/quickstart-images/splitter.png" width="200px" align="left">Splits an incoming event into a list of events, and invokes the components after the splitter for each of them concurrently. Any splitter component can be used: it is the way it is added to the flow that makes it concurrent.


### Pattern

A concurrent splitter has one or both of these transitions:

| Transitions | What happens |
| --- | --- |
| sub-flow and default | Each split goes through the sub-flow on its own thread. Once all the splits have completed the sub-flow, the flow continues with the components after the splitter, on the thread of the consumer. |
| sub-flow only | Each split goes through the sub-flow on its own thread, and the flow ends once all have completed it. |
| default only | Everything after the splitter is the sub-flow: it is invoked for each split on its own thread, and the flow ends once all have completed. |

If a split fails, the splits that have not completed are cancelled and the exception goes to the exception resolver of the flow, as for any other component. Splits complete in any order.

### Invoker Configuration

#### Configuration Options
| Option | Type | Purpose |
| --- | --- | --- |
| concurrentThreads | int | Number of threads available to process the splits. The default is 5. |
| sendSplitsAsSinglePayload | boolean | Whether the components after the sub-flow are invoked once with the list of splits (`true`), or once for each split (`false`, the default). It has no effect without both a sub-flow and components after it. |

#### Sample Usage: with a sub-flow
The sub-flow is a route, built with a `RouteBuilder`. The components after the splitter are optional: without them, call `build()` straight after `concurrentSplitter`.

````java
     public Flow getFlow(ModuleBuilder moduleBuilder, ComponentBuilder componentBuilder)
     {
         return moduleBuilder.getFlowBuilder("Flow").withDescription("Flow description")
             .consumer("consumer", componentBuilder.jmsConsumer() /* ... */ .build())
             .concurrentSplitter("splitter", new MySplitter(),
                 org.ikasan.builder.invoker.Configuration.concurrentSplitterInvoker().setConcurrentThreads(5).withSendSplitsAsSinglePayload(true),
                 builderFactory.getRouteBuilder()
                     .converter("splitConverter", new MyConverter())
                     .producer("splitProducer", new MyProducer()))
             .producer("producer", new MyJoinedProducer()).build();
     }
````

- The sub-flow has to end with a producer, or with a concurrent splitter that has its own sub-flow. Like any other route, it cannot end with a converter, translator or filter.
- The payload a split has at the end of its sub-flow is the one passed on to the components after the splitter.
- The names of the components in a sub-flow have to be unique in the flow.

The "Scheduled Flow" of the [builder pattern sample](../../sample/spring-boot/builder-pattern) uses a sub-flow.

#### Sample Usage: without a sub-flow
Everything after the splitter, here the converter and the producer, is invoked for each split concurrently.

````java
         flowBuilder.withDescription("Flow description")
             .consumer("consumer", consumer)
             .concurrentSplitter("splitter", componentBuilder.listSplitter(),
                 org.ikasan.builder.invoker.Configuration.concurrentSplitterInvoker().setConcurrentThreads(5))
             .converter("converter", new MyConverter())
             .producer("producer", new MyProducer()).build();
````

### Threads

The threads are created when the flow starts and released when it stops, including when a recovery stops and restarts the flow. A change to `concurrentThreads` therefore takes effect the next time the flow is started. The threads are named `<module>-<flow>-<splitter>-split-<number>`.

When the flow stops, splits that are still running have 10 seconds to complete before they are interrupted.

Components in the sub-flow are invoked by several threads at the same time, so they have to be thread-safe.

### Transactions and wiretaps

The splits do not run on the thread of the consumer, so they are not part of its transaction. Anything the sub-flow writes, sends or acknowledges stays done if the flow later fails and rolls back, and is done again if the event is retried.

Wiretaps on the components of the sub-flow are the exception. The payload is captured on the split thread, at the time of the wiretap, but it is saved by the thread of the consumer, in the event's transaction. So they are committed and rolled back with the event, as wiretaps on the rest of the flow are:

| Outcome of the event | Wiretaps on the sub-flow |
| --- | --- |
| Success | Committed with the event |
| Rollback, for example to retry or exclude the event | None are kept for that attempt |
| A split fails and the exception is ignored | Those captured before the failure are committed |

The consumer's thread saves them while it waits for the splits, over one database connection for each event. When there are more than it can keep up with, the splits wait for it. The event can then take longer than it would without wiretaps, above all with a remote database, so avoid wiretaps on sub-flows that do very little work for each split.

A `FlowEventListener` of your own is called on the split threads, outside the transaction. To have it do its transactional work in the event's transaction, implement `DeferrableFlowEventListener`. A `FlowEventJob` of your own can do the same by overriding the `execute` method that takes `transactionalWork`.
