[../](../../README.md)
![IKASAN](../developer/docs/quickstart-images/Ikasan-title-transparent.png)
# Recovery Manager
The [Ikasan Scheduled Recovery Manager](./src/main/java/org/ikasan/recovery/ScheduledRecoveryManager.java) is an implementation of
[RecoveryManager](../spec/recoveryManager/src/main/java/org/ikasan/spec/recovery/RecoveryManager.java) and its role within Ikasan
is to manage and resolve exception scenarios that occur when a Flow is processing an event. Exceptions within Ikasan can be configured 
to cause the recovery manager to behave in the desired manner. 

For example:

- When an `org.ikasan.spec.component.endpoint.EndpointException` is encountered retry every 5000 milliseconds for an indefinite number of retries.  
```properties
ikasan.exceptions.retry-configs.[0].className=org.ikasan.spec.component.endpoint.EndpointException
ikasan.exceptions.retry-configs.[0].delayInMillis=5000
ikasan.exceptions.retry-configs.[0].maxRetries=-1
```
- When an `org.ikasan.spec.component.endpoint.EndpointException` is encountered retry every 5000 milliseconds for 10 retries. If the 10 retries are exceeded stop the flow in error.
```properties
ikasan.exceptions.retry-configs.[0].className=org.ikasan.spec.component.endpoint.EndpointException
ikasan.exceptions.retry-configs.[0].delayInMillis=5000
ikasan.exceptions.retry-configs.[0].maxRetries=10
```
- When an `org.ikasan.spec.component.transformation.TransformationException` is encountered, exclude the event and park it in the hospital service.
```properties
ikasan.exceptions.excludedClasses[0]=org.ikasan.spec.component.transformation.TransformationException
```
When a `java.lang.RuntimeException`, stop the flow in an error state.
```properties
ikasan.exceptions.stopClasses[0]=java.lang.RuntimeException
```

## Matching an exception by its cause

The properties above match only the exception that is thrown. Sometimes the exception thrown is too general to act on, and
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

| Property | Required | Meaning |
|---|---|---|
| `causeClassName` | yes | The cause to look for. Subclasses match. |
| `className` | no | The exception the cause must be wrapped in. Subclasses match. Left out, any exception. |
| `action` | yes | `exclude`, `ignore`, `retry`, `scheduled-retry` or `stop`. Case does not matter. |
| `delayInMillis` | no | `retry` only: milliseconds between retries. Default 5000. |
| `maxRetries` | no | `retry` and `scheduled-retry`: the most retries before the flow is stopped in error. Default -1, no limit. |
| `cronExpression` | for `scheduled-retry` | `scheduled-retry` only: the Quartz cron expression for when to retry. |
| `directCauseOnly` | no | `true` to look only at the direct cause. Default `false`: the whole chain of causes is searched. |

How a cause rule is matched and chosen:

- The exception thrown counts as part of its own chain of causes, so a cause rule for `SQLException` also matches a
  `SQLException` thrown directly.
- **A matching cause rule wins over the rules on the exception thrown** (`excludedClasses`, `ignoredClasses`,
  `retry-configs`, `scheduled-retry-configs` and `stopClasses`). This is what lets a cause rule apply when a broad
  rule such as `stopClasses[0]=java.lang.RuntimeException` would also match.
- If more than one cause rule matches, the first one in the list wins.
- If no cause rule matches, the other rules decide exactly as they did before. A module with no cause rules behaves
  as it always has.
- Searching the chain of causes stops after 100 causes, and a chain that loops back on itself is searched only once.
- A class name that is not on the classpath, an unknown action, or a `scheduled-retry` rule without a valid
  `cronExpression` stops the module from starting, with a message naming the rule.

Like the other `ikasan.exceptions` properties, cause rules apply to every flow in the module, except a flow whose code
sets its own resolver with `withExceptionResolver(...)`. In code, add the same rules with
`ExceptionResolverBuilder.addExceptionCauseToAction(...)`, which can also limit a rule to one component.

Cause rules were added in Ikasan 5.2.1 (IKASAN-2859).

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
