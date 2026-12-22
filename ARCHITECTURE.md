# Ikasan Architecture

This document explains how the Ikasan integration runtime works: how a module is built and started, how an event
travels through a flow, and what happens when something fails. It describes the code on the `5.1.x` line.

- For the concepts at a high level, read [A Quick Overview](QuickOverview.md) first.
- For a list of every module, see the [Module Index](ikasaneip/MODULES.md).
- For build commands and conventions, see [AGENTS.md](AGENTS.md).

Statements marked **(to confirm)** are inferences that the maintainers have not yet reviewed.

## Contents

1. [Core concepts](#1-core-concepts)
2. [Module map](#2-module-map)
3. [Building and starting a module](#3-building-and-starting-a-module)
4. [Event lifecycle through a flow](#4-event-lifecycle-through-a-flow)
5. [Failure handling](#5-failure-handling)
6. [Flow states](#6-flow-states)
7. [Transactions](#7-transactions)
8. [Configuration and persistence](#8-configuration-and-persistence)
9. [Deployment and the wider platform](#9-deployment-and-the-wider-platform)
10. [Extension points](#10-extension-points)
11. [Open questions](#11-open-questions)

---

## 1. Core concepts

| Term | Meaning | Defined in |
|---|---|---|
| **Module** | A deployable integration application that groups related flows. | `spec/module` → `Module` |
| **Flow** | A single business path for events: one consumer followed by a chain of components. | `spec/flow` → `Flow` |
| **Flow element** | Wraps one component inside a flow. It gives the component a name, links to the next element(s) (*transitions*), and has an *invoker* that knows how to call that kind of component. | `spec/flow` → `FlowElement` |
| **Flow event** | The container that moves through a flow: an identifier, a related identifier, a timestamp and a payload. Ikasan does not look inside the payload. | `spec/flow` → `FlowEvent` |
| **Component** | A plain Java object that does one job on the event. The types are Consumer, Converter, Translator, Splitter, Filter, Single/Multi-Recipient Router, Sequencer, Broker and Producer. | `spec/component` |
| **Recovery manager** | Decides what to do when a component throws an exception: retry, stop, exclude the event, or ignore. | `spec/recoveryManager`, `recovery-manager` |
| **Exclusion** | Removing an event that keeps failing from the flow so that later events can carry on. Excluded events are stored for review. | `exclusion` |
| **Hospital** | Lets an operator resubmit or ignore an excluded event. | `hospital` |
| **Error reporting** | Records every error that occurs, with a URI that the other services refer to. | `error-reporting` |
| **Replay** | Records events as they enter a flow so they can be sent through it again later. | `replay` |
| **Wiretap** | Captures copies of events before or after named components, based on triggers. | `wiretap` |
| **Managed resource** | A component with its own start/stop lifecycle (for example a connection) that the flow starts and stops. | `spec/service/management` → `ManagedResource` |
| **Configured resource** | A component whose configuration is stored by the configuration service and applied at runtime. | `spec/service/configuration` → `ConfiguredResource` |

## 2. Module map

```mermaid
flowchart TB
    subgraph API["API (ikasaneip/spec)"]
        spec["Module, Flow, FlowElement, FlowEvent,<br/>component and service interfaces"]
    end
    subgraph Core["Core runtime"]
        builder["builder<br/>(fluent API, Spring Boot auto-configuration)"]
        module["module<br/>(module container, activation, startup control)"]
        flow["flow/visitorPatternFlow<br/>(VisitingInvokerFlow + invokers)"]
    end
    subgraph Services["Services bound to every flow"]
        rm["recovery-manager"]
        ex["exclusion"]
        er["error-reporting"]
        hosp["hospital"]
        rep["replay"]
        wt["wiretap"]
        cfg["configuration-service"]
        mon["monitor"]
    end
    subgraph Components["Components (ikasaneip/component)"]
        comp["converters, filters, routers, splitters,<br/>endpoints: JMS, FTP/SFTP, Kafka, Pulsar, Mongo, S3, ..."]
    end
    subgraph Mgmt["Management"]
        rest["rest/rest-module<br/>(REST API and security of each module)"]
        console["webconsole<br/>(browser console, a client of the REST API)"]
        harvest["harvesting + rest-dashboard-client<br/>(push data to the Dashboard)"]
    end
    builder --> module --> flow
    flow --> rm & ex & er & rep & wt & cfg & mon
    hosp --> ex
    flow --> comp
    rest --> module
    console --> rest
    harvest --> rep & wt & er & ex
    Core -. implements .-> API
    Services -. implements .-> API
```

Everything an integration module needs is pulled in by
`IkasanBaseAutoConfiguration` ([builder/jar](ikasaneip/builder/jar/src/main/java/org/ikasan/builder/IkasanBaseAutoConfiguration.java)).
It imports the auto-configurations for transactions, the web layer, modules, security, REST, monitoring, error
reporting, configuration, system events, replay, wiretap, hospital and exclusion.

## 3. Building and starting a module

### 3.1 Building

A developer describes a module in code with the fluent builder API (see
[IkasanBuilderOverview.md](ikasaneip/builder/jar/IkasanBuilderOverview.md)):

`BuilderFactory` → `ModuleBuilder` → `FlowBuilder` → components → `build()`

`FlowBuilder.build()` ([FlowBuilder.java](ikasaneip/builder/jar/src/main/java/org/ikasan/builder/FlowBuilder.java)) assembles the flow:

1. If the consumer implements `ResubmissionService`, it is used as the flow's resubmission service. Hospital and replay both rely on this ([section 5.4](#54-getting-events-back-into-the-flow-hospital-and-replay)).
2. It gets a per-flow exclusion service, error reporting service and recovery manager from factories in the Spring context.
3. It wires them together: the recovery manager receives the consumer, the exclusion service, the error reporting service and the `ExceptionResolver`.
4. It creates `DefaultFlowConfiguration`, plus an optional `DefaultExclusionFlowConfiguration` if an exclusion flow head was given with `withExclusionFlowHeadElement`.
5. It constructs a `VisitingInvokerFlow`. It also attaches the `FlowEventListener` from the Spring context (by default the wiretap `JobAwareFlowEventListener`), the monitor, and a `MessageHistoryContextListener` if one is needed.

### 3.2 Starting

`ModuleInitialisationServiceImpl` adds each module to the `ModuleContainer` and calls
`ModuleActivatorDefaultImpl.activate(module)`
([module/service](ikasaneip/module/src/main/java/org/ikasan/module/service)). Activation:

1. Sets up wiretap triggers for the module.
2. Reads the **startup control** for each flow (`StartupType`: `AUTOMATIC`, `MANUAL` or `DISABLED`). This is stored, so it survives restarts.
3. Calls `flow.start()` for `AUTOMATIC` flows, unless the flow was recorded as previously stopped.
4. Registers module metadata. Harvesting and housekeeping jobs are scheduled afterwards.

`VisitingInvokerFlow.start()` does the following, in order:

1. Initialises the recovery manager.
2. Applies stored configuration to the monitor, the invokers, every configured component, and the flow itself.
3. Injects the error reporting service and exclusion service into components that need them.
4. Starts the **managed resources** in reverse flow order. A failure is rethrown only if the resource is marked `isCriticalOnStartup()`; otherwise it is logged.
5. Starts the **consumer**, with the flow registered as its listener. If the consumer fails to start, the recovery manager's `recoverOnStart` is called.

## 4. Event lifecycle through a flow

```mermaid
sequenceDiagram
    participant C as Consumer
    participant F as VisitingInvokerFlow
    participant X as ExclusionService
    participant R as ReplayRecordService
    participant I as FlowElementInvokers
    participant RM as RecoveryManager
    C->>F: invoke(flowEvent)
    F->>X: isBlackListed(id)?
    alt event was marked for exclusion
        F->>X: park(event) (stores the excluded event)
        F->>I: run the exclusion flow (if one is configured)
        F->>X: removeBlacklisted(id)
    else normal path
        F->>R: record(event) (if recording is on)
        loop each flow element until next == null
            F->>I: invoker.invoke(...) returns next element
        end
        F->>RM: cancel(id) (if the flow was recovering)
    end
    Note over F,RM: any Throwable → recoveryManager.recover(...)
```

### 4.1 Entry

A consumer receives a message from its source, wraps it in a `FlowEvent` and calls `invoke(FlowEvent)` on the flow
(the flow implements `EventListener`). `VisitingInvokerFlow.invoke(FlowEvent)`
([VisitingInvokerFlow.java](ikasaneip/flow/visitorPatternFlow/src/main/java/org/ikasan/flow/visitorPattern/VisitingInvokerFlow.java)):

1. Creates a `FlowInvocationContext`, which records each component invocation, timings and the last component reached.
2. Asks the exclusion service whether this event's identifier is **blacklisted**, meaning an earlier attempt to process it was marked for exclusion ([section 5.2](#52-exclusion)).
3. If it is not blacklisted:
   - reloads *dynamic* configured resources
   - records the event for replay, if recording is enabled
   - walks the flow
   - saves any changes to dynamic configuration
4. If the flow was recovering, tells the recovery manager that this event identifier succeeded.
5. In every case, notifies the flow invocation context listeners (such as message history) and the monitor.

### 4.2 Walking the flow (the "visitor" pattern)

The flow itself does not know about component types. It repeatedly asks the current element's **invoker** to run it,
and the invoker returns the next element:

```java
while (flowElement != null) {
    flowElement = flowElement.getFlowElementInvoker().invoke(listeners, moduleName, flowName, context, flowEvent, flowElement);
}
```

There is one invoker per component type, in
[flow/visitorPattern/invoker](ikasaneip/flow/visitorPatternFlow/src/main/java/org/ikasan/flow/visitorPattern/invoker).
Each one:

1. Notifies `FlowEventListener`s before the component runs. This is where wiretaps capture events.
2. Records the start of the component invocation in the context.
3. Calls the component. Components may accept either the payload or the whole `FlowEvent`; the invoker finds out which on the first call and remembers it.
4. Records the end of the invocation and notifies listeners after the component.
5. Returns the next element:

| Invoker | Returns |
|---|---|
| Converter, Translator | The default transition. A converter or translator with no next element is an error (`InvalidFlowException`) |
| Filter | The default transition. If the filter drops the event (returns `null`), it returns `null`: the invocation ends normally and the transaction commits |
| Broker | The default transition. If the broker returns a `null` payload, or there is no next element, it returns `null` and the walk ends |
| Single-recipient router | The transition named by the router's result |
| Multi-recipient router | With one target, that target's element. With several, it runs each route to its end itself (optionally cloning the event per route) and returns `null` |
| Splitter | Runs the **rest of the flow once for each split part**, inside the same invocation (and therefore the same transaction), then returns `null` |
| Producer | `null`, which ends the walk |

### 4.3 Concurrency

The flow tracks which threads are active in it. `stop()` waits up to `stopWaitTimeout` (30 seconds by default) for
active invocations to finish before it stops the managed resources. A flow can be multithreaded only if its consumer
implements `MultiThreadedCapable`.

## 5. Failure handling

This is the most important and least obvious part of Ikasan.

```mermaid
flowchart TD
    E[Exception thrown in a component] --> RM[RecoveryManager.recover]
    RM --> RES[ExceptionResolver decides the action<br/>default: Stop]
    RES -->|Ignore| IGN[Nothing happens.<br/>The transaction commits]
    RES -->|ExcludeEvent| EXC[Error reported, event id blacklisted,<br/>ForceTransactionRollbackForEventExclusionException]
    RES -->|Retry / ScheduledRetry| RET[Error reported, flow stopped,<br/>recovery job scheduled,<br/>ForceTransactionRollbackException]
    RES -->|Stop| STP[Error reported, flow stopped,<br/>marked unrecoverable → stoppedInError,<br/>ForceTransactionRollbackException]
    EXC --> RB1[Transaction rolls back.<br/>The source redelivers the event]
    RB1 --> PARK[Redelivered event matches the blacklist →<br/>stored as an ExclusionEvent.<br/>The transaction commits]
    PARK --> HOSP[Hospital: resubmit or ignore]
    RET --> JOB[Recovery job fires after the delay or cron →<br/>flow restarts]
    JOB -->|fails again| RM
    JOB -->|max retries exceeded| STP
```

### 5.1 Deciding the action

`ScheduledRecoveryManager`
([recovery-manager](ikasaneip/recovery-manager/src/main/java/org/ikasan/recovery/ScheduledRecoveryManager.java)) asks
its `ExceptionResolver` to map the exception and the component name to an `ExceptionAction`.

- By default every flow gets one resolver built from the module's `ikasan.exceptions.*` properties
  (`ExceptionConfig`, turned into a resolver by `IkasanBaseAutoConfiguration`).
- A flow's code can replace it with its own, built with `ExceptionResolverBuilder` and set with
  `withExceptionResolver(...)`. In code a rule can also be limited to one component.
- `MatchingExceptionResolver` matches on the exception's class (the closest class wins) and, for cause rules, on its
  chain of causes. A matching cause rule wins over a rule on the class. `ThrowableMessageMatcher` can match on the
  message, but only in a resolver assembled by hand.
- **If nothing matches, or no resolver is configured, the action is `StopAction`.**
- The properties and the matching rules are described in the
  [recovery manager README](ikasaneip/recovery-manager/Readme.md).

Every action except Ignore is first reported to the **error reporting service**. That call returns an *error URI* used
to link the error, the exclusion and the hospital records together.

| Action | Effect |
|---|---|
| `IgnoreAction` | Returns without doing anything, so the transaction commits as normal. |
| `ExcludeEventAction` | Adds the event identifier to the blacklist, then throws `ForceTransactionRollbackForEventExclusionException`. |
| `RetryAction` (delay, maxRetries) | Stops the consumer and managed resources, schedules a Quartz recovery job after the delay, and throws `ForceTransactionRollbackException`. |
| `ScheduledRetryAction` (cron, maxRetries) | Same as Retry, but the recovery job is scheduled by a cron expression. |
| `StopAction` (default) | Stops the flow, marks it *unrecoverable* (state `stoppedInError`), and throws `ForceTransactionRollbackException`. |

### 5.2 Exclusion

Exclusion happens in two steps, so that the event is captured in the same transactional context as the source:

1. **Mark.** The recovery manager blacklists the event identifier (with its error URI and invocation context) and
   forces a rollback. The source system (a JMS broker, for example) therefore still holds the message and redelivers it.
2. **Park.** When the event comes back, `invoke` finds the identifier in the blacklist. It **parks** the event
   (serialises the payload and saves an `ExclusionEvent`), runs the optional *exclusion flow*, and removes the
   identifier from the blacklist. This invocation completes normally, so the message is consumed.

The blacklist is held in memory (`MapBlackListDao`); parked exclusion events are stored in the database.
**(to confirm)** what happens if the module restarts between step 1 and step 2. The blacklist entry would be lost,
so the redelivered event would presumably be processed normally again.

### 5.3 Retry and recovery

While a retry is pending, the flow state is `recovering`. When the Quartz recovery job fires,
`ScheduledRecoveryManager.execute` calls `flow.startFlowDueToRecoveryAttempt()`, which restarts the managed resources
and the consumer.
- If the consumer receives the same event and processes it successfully, the recovery is cancelled for that identifier.
- If the same action recurs on the same component, the attempt counter goes up. Once it passes `maxRetries`
  (unless retries are infinite), the flow becomes unrecoverable, and therefore `stoppedInError`.
- If a *different* error occurs, the current recovery is cancelled and a new one starts.

### 5.4 Getting events back into the flow (hospital and replay)

Both paths go through the consumer's `ResubmissionService.onResubmission(...)`. The consumer then calls the flow's
`invoke(Resubmission)`. This runs the flow like a normal event, **but skips the blacklist check and replay recording**.

- **Hospital** (`HospitalServiceImpl`): an operator resubmits or ignores an excluded event, identified by its error
  URI. Resubmitting deserialises the stored event and passes it to the flow's resubmission service, then deletes the
  exclusion record. Ignoring only deletes the exclusion record. Resubmission is refused while the flow is stopped.
- **Replay** (`ReplayServiceImpl`): recorded events are sent by HTTP `PUT` to the target module's `/rest/replay`
  endpoint ([ReplayApplication](ikasaneip/rest/rest-module/src/main/java/org/ikasan/rest/module/ReplayApplication.java)),
  which hands them to the flow's resubmission service.

A flow can only be resubmitted to if its consumer implements `ResubmissionService`. Examples include
`JmsContainerConsumer` and `ScheduledConsumer`.

## 6. Flow states

`VisitingInvokerFlow.getState()` works out the state from the recovery manager and the consumer, checked in this order:

| State | Condition |
|---|---|
| `recovering` | The recovery manager has a recovery in progress |
| `running` | The consumer is running |
| `stoppedInError` | Starting the flow failed, or the recovery manager marked the flow unrecoverable |
| `paused` | `pause()` was called. The consumer is stopped, but managed resources stay up |
| `stopped` | Anything else |

Operations: `start()`, `startPause()` (start everything but leave the consumer paused), `pause()`, `resume()`, `stop()`.
The monitor is notified after every state change, which drives external notifications.

## 7. Transactions

- **Transaction manager:** JTA through Narayana (Arjuna). `IkasanTransactionConfiguration` in
  [transaction/arjuna](ikasaneip/transaction/arjuna) is imported by `IkasanBaseAutoConfiguration`.
- **Transaction boundaries** come from Spring AOP pointcuts in
  [platform/ikasan-spring-resource](ikasaneip/platform/ikasan-spring-resource/src/main/resources). All use `REQUIRED` propagation:
  - `ikasan-transaction-pointcut-jms.xml` → `jakarta.jms.MessageListener.onMessage(..)`
  - `ikasan-transaction-pointcut-ikasanMessageListener.xml` → `org.ikasan.spec.event.MessageListener.onMessage(..)`
  - `ikasan-transaction-pointcut-eventListener.xml` → `org.ikasan.spec.event.EventListener.invoke(..)`
  - `ikasan-transaction-pointcut-resubmission.xml` → `ResubmissionService.onResubmission(..)`
- **Each integration module picks the pointcuts it needs** with `@ImportResource`. For example, `SchedulerAgentModuleFactory`
  imports the `ikasanMessageListener` pointcut.
- **Rollback** is triggered by the `ForceTransactionRollback*` exceptions thrown by the recovery manager
  ([section 5.1](#51-deciding-the-action)). Ignore and exclusion "park" invocations complete normally, so they commit.

## 8. Configuration and persistence

- **Configured resources.** Components, invokers, monitors and the flow itself can implement `ConfiguredResource`.
  - At flow start, their configuration is loaded from the **configuration service** using their configured resource
    ID. Unless set explicitly, the ID defaults to `moduleName + flowName + componentName`.
  - *Dynamic* configured resources are reloaded before and saved after **every** event.
  - The configuration service stores configuration through Hibernate DAOs
    ([configuration-service](ikasaneip/configuration-service)).
- **Database.** The datasource is set with `datasource.*` properties
  ([ikasan-standalone-persistence](ikasaneip/platform/ikasan-standalone-persistence/src/main/resources/datasource-conf.xml)).
  H2 is available as a standalone option ([ikasan-h2-standalone-persistence](ikasaneip/platform/ikasan-h2-standalone-persistence)).
  Schema changes are managed by Liquibase changelogs in [ikasan-setup](ikasaneip/platform/ikasan-setup).
- **What is stored** (Hibernate DAOs in each service module): flow startup control, configuration, error occurrences,
  exclusion events, replay events, wiretap events and triggers, message history, system events, and in-doubt transactions.
  The exclusion blacklist is in memory only ([section 5.2](#52-exclusion)).
- **Housekeeping** ([housekeeping](ikasaneip/housekeeping)) runs scheduled jobs that clean up replay, wiretap, error, system event, message history and duplicate-filter records. **Harvesting** ([harvesting](ikasaneip/harvesting))
  runs scheduled jobs that push replay, wiretap, error, exclusion, message history, system event, flow state and metadata
  records to the Dashboard through `rest-dashboard-client`.

## 9. Deployment and the wider platform

```mermaid
flowchart LR
    subgraph IM["Integration module (Spring Boot application)"]
        flows["Flows"]
        svc["Services + local DB (H2 or external)"]
        api["REST API (rest-module)"]
        console["Web console (webconsole)"]
    end
    user(["Browser"]) -- "login session" --> console
    console -- "fetch with session and CSRF token" --> api
    subgraph Dash["Ikasan Dashboard (separate application)"]
        ui["UI, search, business streams"]
    end
    subgraph Sched["Ikasan Enterprise Scheduler"]
        agent["Scheduler agent<br/>(an Ikasan module, ootb/module/scheduler-agent)"]
    end
    IM -- "harvesting pushes data" --> Dash
    Dash -- "control: start/stop, resubmit, replay" --> api
    agent -- "is an integration module" --> IM
    Dash -- "job plans" --> agent
```

- **Integration module.** Each one is a standalone Spring Boot application. It is created with
  `IkasanApplicationFactory.getIkasanApplication(...)` and usually generated from one of the
  [Maven archetypes](ikasaneip/developer/mvn-archetype/Readme.md). Every module exposes the REST API described in
  [rest/rest-module/readme.md](ikasaneip/rest/rest-module/readme.md).
- **Web console.** Every module also serves a browser console at the root of its context path
  ([console-guide.md](ikasaneip/webconsole/docs/console-guide.md)). The server renders only the page layout, the login
  page and the CSRF token ([webconsole/jar](ikasaneip/webconsole/jar), package `org.ikasan.web.console`); the browser
  reads and changes everything through `/rest/**` with the user's login session. There are no third-party scripts.
- **Security.** One filter chain serves the console and the REST API
  ([WebSecurityConfig](ikasaneip/rest/rest-module/src/main/java/org/ikasan/rest/module/security/WebSecurityConfig.java)):
  form login with a session for people, HTTP Basic on every request for machine clients such as the Dashboard, and a
  CSRF token for requests that change state and are authenticated by the session. The token is in the console's pages
  and in the `XSRF-TOKEN` cookie, which Swagger UI reads, so a logged-in user can call the API from Swagger UI. Each REST endpoint needs the read,
  write or admin level (`@IkasanRead`, `@IkasanWrite`, `@IkasanAdmin`), described in the
  [REST readme](ikasaneip/rest/rest-module/readme.md#authorisation-levels).
- **Dashboard and Enterprise Scheduler.** These are documented in [ikasaneip/visualisation](ikasaneip/visualisation/readme.md);
  see also the [scheduler architecture](ikasaneip/visualisation/ikasan-scheduler/architecture.md). Their source code is not in
  this repository. The scheduler **agent** is: it is a ready-made integration module in
  [ootb/module/scheduler-agent](ikasaneip/ootb/module/scheduler-agent).

## 10. Extension points

| To add | Implement | Notes |
|---|---|---|
| A new component | The matching interface in [spec/component](ikasaneip/spec/component) | Add `ManagedResource` for lifecycle, `ConfiguredResource` for stored configuration. See [component/Readme.md](ikasaneip/component/Readme.md) |
| A new consumer that supports resubmission and replay | `Consumer` + `ResubmissionService` | Without `ResubmissionService`, hospital resubmission and replay cannot target the flow |
| Custom error handling | An `ExceptionResolver` built with `ExceptionResolverBuilder` | Unmatched exceptions stop the flow |
| Observing events | `FlowEventListener` (before/after each component) or `FlowInvocationContextListener` (per invocation) | The wiretap and message history use these |
| An exclusion flow | Pass a flow element chain to `FlowBuilder.withExclusionFlowHeadElement(...)` | Runs on each parked event |

## 11. Open questions

These need maintainer input before this document is final:

1. Where does the source for the Dashboard and the Enterprise Scheduler dashboard live?
2. What happens to the in-memory exclusion blacklist if a module restarts before the event is redelivered ([section 5.2](#52-exclusion))?
3. Should the top-level `component-factory` module be in the default build (see [AGENTS.md](AGENTS.md#gotchas))?
