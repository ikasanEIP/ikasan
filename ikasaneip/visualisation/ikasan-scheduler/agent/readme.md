![IKASAN](../../../developer/docs/quickstart-images/Ikasan-title-transparent.png)

# Ikasan Enterprise Scheduler Agent

## Introduction
The `Ikasan Enterprise Scheduler Agent` is a standard `Ikasan Enterprise Service Bus` module that has been extended to
provide `No Code` features to the `Ikasan` platform.

### What is No Code?
No code, also known as `no-code` or `zero-code`, refers to a software development approach that allows users to create applications 
or software solutions without writing traditional programming code. Instead of manually writing lines of code, no-code platforms 
provide visual interfaces and pre-built components that users can use to design, customize, and assemble applications through 
drag-and-drop or other simple interactions.

The no-code movement aims to democratize software development and make it accessible to individuals with little to no programming experience. 
With no-code platforms, people from various backgrounds, including business analysts, subject-matter experts, and non-technical users, 
can participate in creating software solutions for their specific needs.

Key characteristics of no-code platforms include:

- **Visual Development**: Users design applications by arranging visual components and defining their behaviors through a graphical interface, eliminating the need for writing code manually.
- **Pre-built Components**: No-code platforms often come with a library of pre-built components and templates that users can customize to suit their requirements.
- **Integration Capabilities**: No-code platforms usually offer integration options to connect with other systems, databases, or APIs without requiring custom code.
- **Rapid Prototyping**: With the simplicity of no-code development, users can quickly create prototypes and iterate on their applications.
- **User-Friendly**: No-code tools are designed to be user-friendly, making them accessible to individuals with diverse technical backgrounds.

### How is No Code Achieved in the Ikasan Enterprise Scheduler Platform?
[Job Plan Template](../dashboard/job-plans/job-plan-templates.md) are managed from with the `Ikasan Enterprise Scheduler Dashboard` in order
to define how a `Job Plan` and its jobs are to be executed. Once the 'Job Plan' is complete, the relevant agents are provisioned via the 
[Agent Job Provision Service](../rest/agent-job-provision-service.md). The `Agent Job Provision Service` de-activates the agent module
and provides jobs configurations to the agent, before re-activating the modules. Upon activation, a flow is created for each job and the
agent is ready to perform the jobs on behalf of any future `Job Plan Instances` that are created.

## Log File Monitoring Service Configuration

The Ikasan Enterprise Scheduler Agent includes a real-time log file monitoring service that streams log file content to authorized users via Server-Sent Events (SSE). This service allows monitoring of job execution logs and system logs in real-time through the Ikasan Enterprise Scheduler Dashboard.

### Security and Path Configuration

For security reasons, the monitoring service restricts file access to only those files located within configured base directories. This prevents unauthorized access to sensitive system files and ensures that only designated log directories can be monitored.

### Configuration Properties

The following properties can be configured in the agent's application properties file to control the behavior of the log file monitoring service:

| Property Name                    | Data Type | Default Value | Description                                                                                                                                                                                                                                                                       |
|----------------------------------|-----------|---------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `sse.log.base.paths`             | String    | `.`           | Comma-separated list of base directory paths from which log files can be monitored. Files can only be accessed if they exist within one of these configured directories. Multiple paths provide flexibility to monitor logs from different locations while maintaining security. |
| `sse.max.stream.threads`         | int       | `100`         | Maximum number of concurrent log file streaming threads allowed. This limit prevents resource exhaustion by capping the number of simultaneous log file monitors.                                                                                                                |
| `sse.thread.wait.time`           | int       | `500`         | Wait time in milliseconds between log file read operations. Lower values provide more real-time updates but consume more resources. Higher values reduce resource usage but may introduce slight delays in log updates.                                                          |
| `sse.inactive.time.millis`       | long      | `300000`      | Time in milliseconds (default: 5 minutes) that a log file can be inactive (no new content) before the monitoring stream is automatically closed. This prevents resource waste on idle connections.                                                                               |

### Configuration Examples

#### Single Base Path (Backward Compatible)
```properties
# Monitor logs only from a single directory
sse.log.base.paths=/var/log/ikasan-agent
```

#### Multiple Base Paths
```properties
# Monitor logs from multiple directories
sse.log.base.paths=/var/log/ikasan-agent,/opt/ikasan/process-logs,/var/log/scheduler-jobs

# Alternative format with whitespace (automatically trimmed)
sse.log.base.paths = /var/log/ikasan-agent , /opt/ikasan/process-logs , /var/log/scheduler-jobs
```

#### Performance Tuning
```properties
# Increase concurrent streams for high-traffic environments
sse.max.stream.threads=200

# More frequent updates (more resource intensive)
sse.thread.wait.time=250

# Longer timeout for slower-updating logs
sse.inactive.time.millis=600000
```

### Path Traversal Protection

The monitoring service implements comprehensive security measures to prevent path traversal attacks:

- All requested file paths are validated against the configured base directories
- Relative paths (e.g., `../../etc/passwd`) are blocked
- Absolute paths outside configured directories are rejected
- URL-encoded path traversal attempts are detected and blocked
- Files can only be accessed if they reside within at least one of the configured base paths

This ensures that even if an attacker attempts to manipulate file paths, they cannot access files outside the designated log directories.

### Best Practices

1. **Restrict Base Paths**: Only configure base paths that contain logs intended for monitoring. Do not use system-wide paths like `/` or `/var`.

2. **Use Absolute Paths**: While relative paths are supported, using absolute paths in configuration eliminates ambiguity.

3. **Monitor Resource Usage**: Adjust `sse.max.stream.threads` based on expected concurrent users and system resources.

4. **Balance Real-time vs Resources**: The `sse.thread.wait.time` setting trades off between update frequency and resource consumption. The default (500ms) provides a good balance for most use cases.

5. **Configure Appropriate Timeouts**: Set `sse.inactive.time.millis` based on your typical log update patterns. Logs that update infrequently may need longer timeouts.

## Ikasan Enterprise Scheduler Agent Job Flows
The following flow descriptions outline each of the flows that are created for each job type.

### File Watcher Job Flows
For each `File Watcher Job` in a `Job Plan`, an individual `File Watcher Job Flow` is created on the relevant agent that
the job is targeted to. This flow is responsible for polling on a regular interval, for the arrival of a file on the file system
of the agent host, and raising a [FileWatcherJobEvent](../../../ootb/module/scheduler-agent/jar/src/main/java/org/ikasan/ootb/scheduler/agent/module/model/FileWatcherJobEvent.java)
and publish that to a BigQueue destination in order for the downstream File Watcher Job Event Processing Flow to determine if
the file has arrived.

There are a fixed number of downstream File Watcher Job Event Processing Flows and the number of those is determined by
configuration parameter `number.of.file.watcher.event.processing.flows`. The default number of File Watcher Job Event Processing Flows
is 10.

> [!IMPORTANT]
> If you are upgrading an Ikasan Scheduler Agent containing file watcher jobs from a version prior to 4.1.1, you are 
> required to set property `file.watcher.job.migration.required=true` in the agent property file in order for the 
> agent to be reconfigured for the new file processing flows.

The below diagram outlines the components and the flow of control that supports the `File Watcher Job`. 

![fwj](../../images/file-watcher-job.png)

#### Components
The flow comprises the following components, that when combined, fulfil the functional requirements
of the `File Watcher Job`.
##### File Consumer
An instance of a [Scheduled Consumer](../../../component/endpoint/quartz-schedule/Readme.md)
that is responsible for firing on a regular schedule.
 
##### JobExecution to FileEventWatcherJobEvent Converter  
An instance of a [Converter](../../../component/converter/Readme.md) that populates the [FileWatcherJobEvent](../../../ootb/module/scheduler-agent/jar/src/main/java/org/ikasan/ootb/scheduler/agent/module/model/FileWatcherJobEvent.java)
based upon its configuration.

##### Context Instances Active Filter
An instance of a [Filter](../../../component/filter/Readme.md) that allows an event to be raised once only
if there are any active job plan instances for the job plan the event relates to.

##### File Watcher Event Correlation Identifier Splitter
An implementation of a [Splitter](../../../spec/component/src/main/java/org/ikasan/spec/component/splitting/Splitter.java) that 
creates a [FileWatcherJobEvent](../../../ootb/module/scheduler-agent/jar/src/main/java/org/ikasan/ootb/scheduler/agent/module/model/FileWatcherJobEvent.java)
for each active job plan instance that the event relates to.

##### File Watcher Job Queue Size Weighted Router
An implementation of a [SingleRecipientRouter](../../../spec/component/src/main/java/org/ikasan/spec/component/routing/SingleRecipientRouter.java)
that is responsible for determining the size of the downstream BigQueue and publishes the [FileWatcherJobEvent](../../../ootb/module/scheduler-agent/jar/src/main/java/org/ikasan/ootb/scheduler/agent/module/model/FileWatcherJobEvent.java)
to the route with the smallest queue size.

##### No File Watcher Flows Available Producer
A [Producer](../../../spec/component/src/main/java/org/ikasan/spec/component/endpoint/Producer.java)
that raised an EndpointException to raise alerts that there are no File Watcher Event Producers configured.

##### File Watcher Event Producer
A [BigQueueProducer](../../../component/endpoint/big-queue/src/main/java/org/ikasan/component/endpoint/bigqueue/producer/BigQueueProducer.java)
that published the [FileWatcherJobEvent](../../../ootb/module/scheduler-agent/jar/src/main/java/org/ikasan/ootb/scheduler/agent/module/model/FileWatcherJobEvent.java)
to the relevant file watcher job event processing outbound queue.

For the value associated with `number.of.file.watcher.event.processing.flows`, n number of `File Watcher Job Event Processing Flows`
will be created. The responsibility of these flows is to determine if a file has arrived, and raising an event to dashboard 
when the file is detected.

![fwj](../../images/file-watcher-job-event-processing-flow.png)


##### File Event BigQueue Consumer
A [BigQueueConsumer](../../../component/endpoint/big-queue/src/main/java/org/ikasan/component/endpoint/bigqueue/consumer/BigQueueConsumer.java)
that consumes a [FileWatcherJobEvent](../../../ootb/module/scheduler-agent/jar/src/main/java/org/ikasan/ootb/scheduler/agent/module/model/FileWatcherJobEvent.java)
that requires processing.

##### File Matching Broker
An implementation of a [Broker](../../../spec/component/src/main/java/org/ikasan/spec/component/endpoint/Broker.java)
that delegates to the  [DynamicFileMatcher](../../../component/endpoint/utility-endpoint/src/main/java/org/ikasan/component/endpoint/filesystem/messageprovider/DynamicFileMatcher.java)
to a determine if the file that the [FileWatcherJobEvent](../../../ootb/module/scheduler-agent/jar/src/main/java/org/ikasan/ootb/scheduler/agent/module/model/FileWatcherJobEvent.java)
is interested in has arrived on the filesystem. The event is enriched with the file details if the file exists, otherwise the event is dropped.

##### File Age Filter
An instance of a [Filter](../../../component/filter/Readme.md) that detects the age of the file and
only allows events to flow if the file has been on the file system for a period of time.

##### Duplicate Message Filter
An instance of a [Filter](../../../component/filter/Readme.md) that allows an event to be raised once only
upon the arrival of a file.

##### File Move Broker
An implementation of a [Broker](../../../spec/component/src/main/java/org/ikasan/spec/component/endpoint/Broker.java) that
will move the received file to a certain location if it is configured to do so.

##### Blackout Router
An implementation of a [SingleRecipientRouter](../../../spec/component/src/main/java/org/ikasan/spec/component/routing/SingleRecipientRouter.java)
that is responsible for determining if the current execution time falls within a blackout window. If is does the message is forwarded to 
the `Publish Scheduled Status Filter` otherwise it is published to the `Scheduled Status Producer`.

##### Scheduled Status Producer
A [BigQueueProducer](../../../component/endpoint/big-queue/src/main/java/org/ikasan/component/endpoint/bigqueue/producer/BigQueueProducer.java)
that published the [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java)
to the agent outbound queue. 

##### Publish Scheduled Status Filter
An instance of a [Filter](../../../component/filter/Readme.md) that determines
if the scheduler agent should send the [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java)
to the Ikasan Enterprise Scheduler Dashboard.

##### Blackout Scheduled Status Producer
A [BigQueueProducer](../../../component/endpoint/big-queue/src/main/java/org/ikasan/component/endpoint/bigqueue/producer/BigQueueProducer.java)
that published the [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java)
to the agent outbound queue.

### Scheduled Job Flow
For each `Scheduled Job` in a `Job Plan`, an individual `Scheduled Job Flow` is created on the relevant agent that
the job is targeted to. This flow is responsible for firing a time based event, and notifying `Ikasan Enterprise Scheduler Dashboard`
when that event has occurred.

The below diagram outlines the components and the flow of control that supports the `Scheduled Job`.

![sj](../../images/scheduled-job.png)

#### Components
The flow comprises the following components, that when combined, fulfil the functional requirements
of the `Scheduled Job`.

##### Scheduled Consumer
An instance of a [CorrelatingScheduledConsumer](../../../component/endpoint/quartz-schedule/src/main/java/org/ikasan/component/endpoint/quartz/consumer/CorrelatingScheduledConsumer.java)
that fires time based events based on [Quartz Cron Expression](http://www.quartz-scheduler.org/documentation/quartz-2.3.0/tutorials/crontrigger.html) that fires
triggers that contain a correlating identifier that represents the job plan instance identifier.

##### Context Instance Active Filter
An instance of a [Filter](../../../component/filter/Readme.md) that checks that there is a corresponding 
job plan instance that is active for the correlation identifier. 
See [ScheduledContextEventContextInstancesActiveFilter](../../../ootb/module/scheduler-agent/jar/src/main/java/org/ikasan/ootb/scheduler/agent/module/component/filter/ScheduledContextEventContextInstancesActiveFilter.java)
for details of the implementation.

##### JobExecution to ScheduledProcessEvent Converter
An implementation of a [Converter](../../../spec/component/src/main/java/org/ikasan/spec/component/transformation/Converter.java)
that is responsible for converting a [JobExecutionContext](https://www.quartz-scheduler.org/api/2.1.7/org/quartz/JobExecutionContext.html)
to a [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java).

##### Blackout Router
An implementation of a [SingleRecipientRouter](../../../spec/component/src/main/java/org/ikasan/spec/component/routing/SingleRecipientRouter.java)
that is responsible for determining if the current execution time falls within a blackout window. If is does the message is forwarded to
the `Publish Scheduled Status Filter` otherwise it is published to the `Scheduled Status Producer`.

##### Scheduled Status Producer
A [BigQueueProducer](../../../component/endpoint/big-queue/src/main/java/org/ikasan/component/endpoint/bigqueue/producer/BigQueueProducer.java)
that published the [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java)
to the agent outbound queue.

##### Publish Scheduled Status Filter
An instance of a [Filter](../../../component/filter/Readme.md) that determines
if the scheduler agent should send the [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java)
to the Ikasan Enterprise Scheduler Dashboard.

##### Blackout Scheduled Status Producer
A [BigQueueProducer](../../../component/endpoint/big-queue/src/main/java/org/ikasan/component/endpoint/bigqueue/producer/BigQueueProducer.java)
that published the [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java)
to the agent outbound queue.

### Command Execution Job Flow
For each `Command Execution Job` in a `Job Plan`, an individual `Command execution Job Flow` is created on the relevant agent that
the job is targeted to. This flow is responsible starting an external process that represents the work that 
is done by the scheduler. The `Command Execution Job` notifies the `Ikasan Enterprise Scheduler Dashboard` when the job starts and
also monitors the process until it is complete. Once the job is complete the `Ikasan Enterprise Scheduler Dashboard` is notified of
success or failure outcome of the job.

> [!IMPORTANT] 
> When the Ikasan Scheduler Agent executes a command execution job, a separate process is forked and it is the responsibility
> of the `Job Monitoring Broker` to monitor for the successful completion or error completion of the job. As with all process management,
> a job that is being monitored can timeout after a period of time, at which point the process managing the job will be terminated and 
> an error returned to the Ikasan Enterprise Scheduler Dashboard. The default timeout is 240 minutes (4 hours). However this can be configured
> to any number of minutes. 
>
> There are 2 configurations that need to be understood in order to extend the job execute timeout. The `ikasan.default.transaction.timeout.seconds`
> MUST be greater than the `job.monitoring.broker.timeout.minutes`. Please be mindful of the minutes vs seconds precision of the 2 different configurations.
>
> | Property Name                              | Data Type | Description                                                                                |
> |--------------------------------------------|-----------|--------------------------------------------------------------------------------------------|
> | job.monitoring.broker.timeout.minutes      | long      | The timeout in minutes for that the job monitoring broker will wait for a job to complete. |
> | ikasan.default.transaction.timeout.seconds | long      | The transaction timeout in seconds that is assigned to the transaction manager.            |

The below diagram outlines the components and the flow of control that supports the `Command Execution Job`.

![cej](../../images/command-execution-job.png)

#### Components
The flow comprises the following components, that when combined, fulfil the functional requirements
of the `Command Execution Job`.

##### Job Consumer
A [BigQueueConsumer](../../../component/endpoint/big-queue/src/main/java/org/ikasan/component/endpoint/bigqueue/consumer/BigQueueConsumer.java)
that consumes a [SchedulerJobInitiationEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/SchedulerJobInitiationEvent.java)
from the agent dedicated inbound job queue.

##### JobInitiationEvent to ScheduledProcessEvent Converter
An implementation of a [Converter](../../../spec/component/src/main/java/org/ikasan/spec/component/transformation/Converter.java)
that is responsible for converting a [SchedulerJobInitiationEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/SchedulerJobInitiationEvent.java)
to a [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java).

##### Job Starting Broker
An implementation of a [Broker](../../../spec/component/src/main/java/org/ikasan/spec/component/endpoint/Broker.java) that
is responsible for starting the process that executes the job and enriching the [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java)
with details of the process that was started.

##### Job MR Router
A [RecipientListRouter](../../../component/router/multirecipient/src/main/java/org/ikasan/component/router/multirecipient/RecipientListRouter.java) that routes the
[ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java) to the
`Status Producer` to update the `Ikasan Enterprise Scheduler Dashboard` with the job starting status and the `Job Monitoring Broker` to monitor the underlying process. 

##### Job Monitoring Broker
An implementation of a [Broker](../../../spec/component/src/main/java/org/ikasan/spec/component/endpoint/Broker.java) that
is responsible for monitoring the process associated with the job and enriching the [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java)
with details of the outcome of the job.

##### Status Producer
A [BigQueueProducer](../../../component/endpoint/big-queue/src/main/java/org/ikasan/component/endpoint/bigqueue/producer/BigQueueProducer.java)
that published the [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java)
to the agent outbound queue.

## Ikasan Enterprise Scheduler Agent Utility Flows
There are 2 utility flows in an `Ikasan Enterprise Scheduler Agent`.

### Log Housekeeping Flow

![lhf](../../images/log-housekeeping-flow.png)

#### Components
The flow comprises the following components, that when combined, fulfil the functional requirements
of the `Log Housekeeping`.

##### Scheduled Consumer
An instance of a [ScheduledConsumer](../../../component/endpoint/quartz-schedule/src/main/java/org/ikasan/component/endpoint/quartz/consumer/ScheduledConsumer.java)
that fires time based events based on [Quartz Cron Expression](http://www.quartz-scheduler.org/documentation/quartz-2.3.0/tutorials/crontrigger.html). For the
purpose of housekeeping this job will fire on regular intervals.

#### Log Files Process
An instance of a [HousekeepLogFilesProcess](../../../ootb/module/scheduler-agent/jar/src/main/java/org/ikasan/ootb/scheduler/agent/module/component/endpoint/producer/HousekeepLogFilesProcess.java)
that cleans up and archives process log files depending upon the values provided on the 
[HousekeepLogFilesProcessConfiguration](../../../ootb/module/scheduler-agent/jar/src/main/java/org/ikasan/ootb/scheduler/agent/module/component/endpoint/producer/configuration/HousekeepLogFilesProcessConfiguration.java).

All values are configurable from the agent properties file:

| Property Name                              | Description                                                             |
|--------------------------------------------|-------------------------------------------------------------------------|
| housekeep.log.files.process.log-folder     | The folder that the process logs are written to.                        |
| housekeep.log.files.process.ttl.days       | An Integer representing the number of days to retain process log files. |
| housekeep.log.files.process.should-archive | A boolean flag to indicate if the process logs should be archived.      |
| housekeep.log.files.process.should-move    | A boolean flag to indicate if the process logs should be moved.         |
| housekeep.log.files.process.move-folder    | String value representing the folder to move the archived logs to.      |

### Scheduled Process Event Outbound Flow

![speof](../../images/scheduled-process-event-housebound-flow.png)

#### Components
The flow comprises the following components, that when combined, fulfil the functional requirements
of sending [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java)
to the `Ikasan Enterprise Scheduler Dashboard`.

##### Scheduled Event Consumer
A [BigQueueConsumer](../../../component/endpoint/big-queue/src/main/java/org/ikasan/component/endpoint/bigqueue/consumer/BigQueueConsumer.java)
that consumes a [ContextualisedScheduledProcessEvent](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java)
from the agent outbound job queue.

##### Dashboard Producer
A [ScheduledProcessEventRestProducer](../../../ootb/module/scheduler-agent/jar/src/main/java/org/ikasan/ootb/scheduler/agent/module/component/endpoint/producer/ScheduledProcessEventRestProducer.java)
that is responsible for publishing [ContextualisedScheduledProcessEvents](../../../spec/service/scheduled/src/main/java/org/ikasan/spec/scheduled/event/model/ContextualisedScheduledProcessEvent.java) 
to the `Ikasan Enterprise Scheduler Dashboard`. 

