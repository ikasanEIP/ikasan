[../](../../README.md)
![IKASAN](../developer/docs/quickstart-images/Ikasan-title-transparent.png)
# Recovery Manager
The [Ikasan Scheduled Recovery Manager](./src/main/java/org/ikasan/recovery/ScheduledRecoveryManager.java) is an implementation of
[RecoveryManager](../spec/recoveryManager/src/main/java/org/ikasan/spec/recovery/RecoveryManager.java). Every flow has
one. When an exception is thrown while the flow is processing an event, the recovery manager asks the flow's
[ExceptionResolver](./src/main/java/org/ikasan/exceptionResolver/ExceptionResolver.java) what to do, then does it.

You tell the resolver what to do with each kind of exception, either in the module's properties, which is the usual
way, or in the code that builds a flow.

## Contents
- [The actions](#the-actions)
- [Setting exception handling from properties](#setting-exception-handling-from-properties)
- [How a rule is chosen](#how-a-rule-is-chosen)
- [Matching an exception by its cause](#matching-an-exception-by-its-cause)
- [Setting exception handling in code](#setting-exception-handling-in-code)
- [Things to watch for](#things-to-watch-for)
- [Checking what happened](#checking-what-happened)
- [Sequence diagrams](#ikasan-scheduled-recovery-manager-sequence-diagrams)

## The actions

| Action | What happens |
|---|---|
| Exclude | The error is reported, the event is taken out of the flow and parked as an exclusion, and the flow carries on with the next event. Exclusions can be resubmitted or ignored later, for example from the console. |
| Ignore | Nothing is reported and nothing is rolled back: the flow carries on as if there had been no exception. |
| Retry | The error is reported, the transaction is rolled back and the flow is stopped, then started again after a delay so the event is tried again. When the retries run out, the flow is stopped in error. |
| Scheduled retry | As Retry, but the flow is started again on a Quartz cron schedule instead of after a delay. |
| Stop | The error is reported, the transaction is rolled back and the flow is stopped in error. Someone has to start it again. **This is the default for an exception no rule matches.** |

## Setting exception handling from properties

Add rules under `ikasan.exceptions` in the module's `application.properties` (or `application.yml`). A rule names an
exception class; subclasses match too.

| Property | Action | Fields |
|---|---|---|
| `ikasan.exceptions.excludedClasses[n]` | Exclude | The exception class. |
| `ikasan.exceptions.ignoredClasses[n]` | Ignore | The exception class. |
| `ikasan.exceptions.retry-configs[n]` | Retry | `className`; `delayInMillis` between retries; `maxRetries`, where -1 means no limit. |
| `ikasan.exceptions.scheduled-retry-configs[n]` | Scheduled retry | `className`; `cronExpression`; `maxRetries`, where -1 means no limit. |
| `ikasan.exceptions.stopClasses[n]` | Stop | The exception class. |
| `ikasan.exceptions.cause-rules[n]` | Any of the above | Matches the exception by its cause. See [Matching an exception by its cause](#matching-an-exception-by-its-cause). |

`[n]` counts from 0 in each list. Older examples write `retry-configs.[0]` with a dot; both forms work.

For example:

- When an `EndpointException` is thrown, retry every 5 seconds without a limit.
```properties
ikasan.exceptions.retry-configs[0].className=org.ikasan.spec.component.endpoint.EndpointException
ikasan.exceptions.retry-configs[0].delayInMillis=5000
ikasan.exceptions.retry-configs[0].maxRetries=-1
```
- When an `EndpointException` is thrown, retry every 5 seconds, 10 times at most; after that, stop the flow in error.
```properties
ikasan.exceptions.retry-configs[0].className=org.ikasan.spec.component.endpoint.EndpointException
ikasan.exceptions.retry-configs[0].delayInMillis=5000
ikasan.exceptions.retry-configs[0].maxRetries=10
```
- When a `java.net.ConnectException` is thrown, retry every 15 minutes during the day, without a limit.
```properties
ikasan.exceptions.scheduled-retry-configs[0].className=java.net.ConnectException
ikasan.exceptions.scheduled-retry-configs[0].cronExpression=0 0/15 7-19 * * ?
ikasan.exceptions.scheduled-retry-configs[0].maxRetries=-1
```
- When a `TransformationException` is thrown, exclude the event.
```properties
ikasan.exceptions.excludedClasses[0]=org.ikasan.spec.component.transformation.TransformationException
```
- When a `com.acme.DuplicateRecordException` is thrown, ignore it and carry on.
```properties
ikasan.exceptions.ignoredClasses[0]=com.acme.DuplicateRecordException
```
- When any other `RuntimeException` is thrown, stop the flow in error.
```properties
ikasan.exceptions.stopClasses[0]=java.lang.RuntimeException
```

The same rules in `application.yml`:
```yaml
ikasan:
  exceptions:
    retry-configs:
      - className: org.ikasan.spec.component.endpoint.EndpointException
        delayInMillis: 5000
        maxRetries: -1
    scheduled-retry-configs:
      - className: java.net.ConnectException
        cronExpression: "0 0/15 7-19 * * ?"
        maxRetries: -1
    excludedClasses:
      - org.ikasan.spec.component.transformation.TransformationException
    ignoredClasses:
      - com.acme.DuplicateRecordException
    stopClasses:
      - java.lang.RuntimeException
```

The modules made from the Ikasan Maven archetypes start with three of these rules: retry an `EndpointException` every
5 seconds without a limit, exclude on a `TransformationException`, and stop on any other `RuntimeException`.

### Which flows the rules apply to

The rules in the properties make up one resolver, which is given to **every flow in the module**. A flow whose code
sets its own resolver with `withExceptionResolver(...)` does not use the properties at all: its own resolver replaces
them, it does not add to them. See [Setting exception handling in code](#setting-exception-handling-in-code).

## How a rule is chosen

When an exception is thrown in a component:

1. Rules set in code for that component (see [Setting exception handling in code](#setting-exception-handling-in-code))
   are looked at first, then the rules for the whole flow. The steps below apply to each in turn.
2. If a [cause rule](#matching-an-exception-by-its-cause) matches, it wins. If more than one matches, the first one
   in the list wins.
3. Otherwise, of the rules whose class the exception is an instance of, **the closest class wins**. With a retry rule
   for `EndpointException` and a stop rule for `RuntimeException`, an `EndpointException` is retried and an
   `IllegalStateException` stops the flow.
4. If no rule matches, the flow is stopped in error.

Only the class of the exception thrown is looked at, not its message. Its cause is looked at only by cause rules.

## Matching an exception by its cause

The rules above match only the exception that is thrown. Sometimes the exception thrown is too general to act on, and
what matters is what caused it: for example an `EndpointException` wrapping a `java.sql.SQLRecoverableException`.
For these cases add cause rules under `ikasan.exceptions.cause-rules`.

- When any exception is thrown that was caused by a `java.sql.SQLRecoverableException`, retry every 5000 milliseconds
  without a limit.
```properties
ikasan.exceptions.cause-rules[0].causeClassName=java.sql.SQLRecoverableException
ikasan.exceptions.cause-rules[0].action=retry
ikasan.exceptions.cause-rules[0].delayInMillis=5000
ikasan.exceptions.cause-rules[0].maxRetries=-1
```
- When an `EndpointException` is thrown that was caused by a `com.acme.BadRecordException`, exclude the event.
```properties
ikasan.exceptions.cause-rules[1].className=org.ikasan.spec.component.endpoint.EndpointException
ikasan.exceptions.cause-rules[1].causeClassName=com.acme.BadRecordException
ikasan.exceptions.cause-rules[1].action=exclude
```

The same rules in `application.yml`:
```yaml
ikasan:
  exceptions:
    cause-rules:
      - causeClassName: java.sql.SQLRecoverableException
        action: retry
        delayInMillis: 5000
        maxRetries: -1
      - className: org.ikasan.spec.component.endpoint.EndpointException
        causeClassName: com.acme.BadRecordException
        action: exclude
```

| Field | Required | Meaning |
|---|---|---|
| `causeClassName` | yes | The cause to look for. Subclasses match. |
| `className` | no | The exception the cause must be wrapped in. Subclasses match. Left out, any exception. |
| `action` | yes | `exclude`, `ignore`, `retry`, `scheduled-retry` or `stop`. Case does not matter. |
| `delayInMillis` | no | `retry` only: milliseconds between retries. Default 5000. |
| `maxRetries` | no | `retry` and `scheduled-retry`: the most retries before the flow is stopped in error. Default -1, no limit. |
| `cronExpression` | for `scheduled-retry` | `scheduled-retry` only: the Quartz cron expression for when to retry. |
| `directCauseOnly` | no | `true` to look only at the direct cause. Default `false`: the whole chain of causes is searched. |

- The exception thrown counts as part of its own chain of causes, so a cause rule for `SQLException` also matches a
  `SQLException` thrown directly.
- **A matching cause rule wins over the other rules**, so it applies even when a broad rule such as
  `stopClasses[0]=java.lang.RuntimeException` would also match. If no cause rule matches, the other rules decide as
  they always have.
- Searching the chain of causes stops after 100 causes, and a chain that loops back on itself is searched only once.
- An unknown action, or a `scheduled-retry` rule without a valid `cronExpression`, stops the module from starting,
  with a message naming the rule.

Cause rules were added in Ikasan 5.2.1 (IKASAN-2859).

## Setting exception handling in code

Build a resolver with the `ExceptionResolverBuilder` from the `BuilderFactory`, and set it on the flow. The actions
come from `OnException`: `excludeEvent()`, `ignoreException()`, `retry(delay, maxRetries)`,
`retryIndefinitely(delay)`, `scheduledCronRetry(cronExpression, maxRetries)` and `stop()`.

```java
Flow flow = moduleBuilder.getFlowBuilder("My Flow")
    .withExceptionResolver(builderFactory.getExceptionResolverBuilder()
        .addExceptionToAction(TransformationException.class, OnException.excludeEvent())
        .addExceptionToAction(EndpointException.class, OnException.retryIndefinitely(5000))
        // only for one component
        .addExceptionToAction("My Producer", EndpointException.class, OnException.retry(10000, 3))
        // by cause: any exception caused by a SQLRecoverableException
        .addExceptionCauseToAction(SQLRecoverableException.class, OnException.retryIndefinitely(5000))
        .build())
    .consumer(...)
    ...
    .build();
```

In code, a rule can be limited to one component, which the properties cannot do. Remember that this resolver replaces
the rules in the properties for this flow: repeat any of them you still want.

## Things to watch for

- **Leaving out `maxRetries` in `retry-configs` or `scheduled-retry-configs` does not mean "no limit".** It is 0,
  and the flow gets a single retry before it is stopped in error. Set `maxRetries=-1` for no limit. (In `cause-rules`
  it does default to -1.)
- **Leaving out `delayInMillis` in `retry-configs` means a delay of 0**, so the flow is retried at once, over and over.
  Always set it. (In `cause-rules` it defaults to 5000.)
- **An ignored exception leaves no trace.** It is not reported to the error reporting service, so it does not appear
  on the console's Errors page. Ignore only what you are sure is harmless.
- **List each class once.** When the same class appears in two lists, which action wins is not something to rely on.
- **A class name that is not on the module's classpath stops the module from starting.**
- **A broad stop rule, such as `RuntimeException`, catches every exception no closer rule matches.** That is usually
  what you want; to treat one of those exceptions differently, add a rule for its own class or a cause rule.

## Checking what happened

Each time an exception is resolved, the recovery manager writes a line to the module's log at INFO:
```
RecoveryManager resolving to [...] for componentName[My Converter] exception [error - bad number received [5]]
```
The action in square brackets shows which rule was chosen. Reported errors are listed on the console's Errors page,
and excluded events on its Exclusions page.

## Ikasan Scheduled Recovery Manager Sequence Diagrams
The following section contains a number of sequence diagrams that out line the interactions that occur for a number of different use cases.

### Use Case 1. An exception is thrown that causes the recovery manager to retry. The flow successfully recovers on the first retry attempt. 
![seq1](../developer/docs/quickstart-images/ikasan-recovery-manager-recover-sucessful.png)

### Use Case 2. An exception is thrown that causes the recovery manager to retry. The flow does not recover and continues to retry.
![seq2](../developer/docs/quickstart-images/ikasan-recovery-manager-continue-recovery.png)

### Use Case 3. An exception is thrown that causes the recovery manager to retry. The flow does not recover and continues to retry, however it has exceeded the retry limit and has stopped in error.
![seq3](../developer/docs/quickstart-images/ikasan-recovery-manager-exceeds-retries.png)

### Use Case 4. An exception is thrown that causes the recovery manager to retry. The recovery manager attempts to recover, however and exception is thrown in the start method of the consumer. The recovery continues and is successful on the next recovery attempt. 
![seq4](../developer/docs/quickstart-images/ikasan-recovery-manager-recovery-fails-due-to-exception-in-start.png)

### Use Case 5. An exception is thrown that causes the recovery manager to exclude an event.
![seq5](../developer/docs/quickstart-images/ikasan-recovery-manager-exclude.png)

### Use Case 6. An exception is thrown that causes the recovery manager to stop the flow in an error state.
![seq6](../developer/docs/quickstart-images/ikasan-recovery-manager-stop-flow.png)
