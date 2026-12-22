![Problem Domain](../../developer/docs/quickstart-images/Ikasan-title-transparent.png)
# Rest Module
Every Ikasan Integration Module exposes a number of REST service endpoints that allow any user or client to interact with it.
 
All Ikasan Module REST service endpoints require  Authorisation HTTP header to be send along with data payload. 
Authorisation Header has a form of "Basic {TOKEN}". The {TOKEN} can be obtained from Login Endpoint by
providing user credentials.


## Authorisation levels
Each endpoint requires one of three levels. `ALL` and `WebServiceAdmin`, the authority the Dashboard uses, reach every endpoint.

| Level | Authorities | Endpoints |
|---|---|---|
| read (`@IkasanRead`) | `ALL`, `WebServiceAdmin`, `WriteBlueConsole`, `ReadBlueConsole` | the `GET` endpoints of configuration, metadata, module control, scheduler (including trigger-now), system events, wiretap (including a single event), errors and exclusions (including a single error or exclusion, errors by uri, and the actions taken on exclusions), filters, file filters, module version and the current user |
| write (`@IkasanWrite`) | `ALL`, `WebServiceAdmin`, `WriteBlueConsole` | flow state and startup mode changes, configuration update and delete, wiretap trigger create and delete, scheduler standby and resume, replay, resubmission |
| admin (`@IkasanAdmin`) | `ALL`, `WebServiceAdmin` | everything else: in-doubt transactions, log files, filter and file filter changes, persistence, error and exclusion housekeeping, module activation, context listeners |

The full list is pinned by `RestEndpointLevelsTest`. A user without the required level gets `403`.

A browser that is logged in to the module (session cookie, no `Authorization` header) can call the same endpoints.
`POST`, `PUT` and `DELETE` requests from such a browser must send the CSRF token in the `X-CSRF-TOKEN` header.
The module puts the token in the console's pages and in the `XSRF-TOKEN` cookie. Scripts on the module's own pages
can read that cookie; other sites cannot. Requests with an `Authorization` header need no token.

## Swagger UI

Every module serves Swagger UI, which lists every endpoint and lets you call it with **Try it out**. Open it from
**REST API** in the web console, or at `/<context-path>/swagger-ui.html`.

- **Logged in to the console:** every call works, including `POST`, `PUT` and `DELETE`, as the logged-in user.
  Swagger UI sends the session cookie and the CSRF token from the `XSRF-TOKEN` cookie.
- **As another user:** click **Authorize**, enter an Ikasan user name and password under `basicAuth`, and close the
  dialog. Calls then carry an `Authorization: Basic` header and run as that user. Swagger UI forgets the credentials
  when the page is reloaded. Opening Swagger UI itself still needs a console login, unless the module lists its
  addresses in `ikasan.additional.unsecured.endpoint`.

Either way the endpoint's [authorisation level](#authorisation-levels) applies: a user without it gets `403`.

| Property | Effect |
|---|---|
| `springdoc.swagger-ui.enabled=false` | Turns Swagger UI off. |
| `springdoc.swagger-ui.csrf.enabled=false` | Swagger UI stops sending the CSRF token, so it can only change state after **Authorize**. Ikasan sets it to `true`. |

## Module Control Service
The set of REST endpoints which allows you to:
 - inquire runtime state of module flows
 - change flow state
 - change flow startup type
 
 
### GET Flows state

| Parameter                            | Value                                                                                                     | 
|--------------------------------------|-----------------------------------------------------------------------------------------------------------|
| Request Method                       | GET                                                                                                       |
| Service Context                      | {module-root-context}/rest/moduleControl/{moduleName}                                                     |
| Requires Path parameter moduleName   | Module Name                                                                                               |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                                             |
| Returns                              | HTTP 200 status and  json serialised [ModuleDto](src/main/java/org/ikasan/rest/module/dto/ModuleDto.java) |
 
 <details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
{
  "name": "sampleFileIntegrationModule",
  "flows": [
    {
      "name": "sourceFileFlow",
      "state": "stopped",
      "stateChangeTimestamp": 1765540800000
    },
    {
      "name": "targetFileFlow",
      "state": "running",
      "stateChangeTimestamp": 1765541100000
    }
  ]
}
````
</p>
</details>


### GET Flow state

| Parameter                            | Value                                                                                                                  | 
|--------------------------------------|------------------------------------------------------------------------------------------------------------------------|
| Request Method                       | GET                                                                                                                    |
| Service Context                      | {module-root-context}/rest/moduleControl/{moduleName}/{flowName}                                                       |
| Requires Path parameter moduleName   | Module Name                                                                                                            |
| Requires Path parameter flowName     | Flow Name                                                                                                              |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                                                          |
| Returns                              | HTTP 200 status with below payload. A json serialised [FlowDto](src/main/java/org/ikasan/rest/module/dto/FlowDto.java) |

<details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
    {
      "name": "sourceFileFlow",
      "state": "stopped",
      "stateChangeTimestamp": 1765540800000
    }
````

`stateChangeTimestamp` is when the flow entered its current state, in milliseconds since the epoch. The module keeps it
in memory only, so after a restart it is no earlier than when the flow was created. It is `null` for a flow that does
not record it.
 
</p>
</details>


### Change Flow state

| Parameter                            | Value                                                                                                    | 
|--------------------------------------|----------------------------------------------------------------------------------------------------------|
| Request Method                       | PUT                                                                                                      |
| Service Context                      | {module-root-context}/rest/moduleControl                                                                 |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                                            |
| Payload                              | A json serialised [ChangeFlowStateDto](src/main/java/org/ikasan/rest/module/dto/ChangeFlowStateDto.java) |
| Returns                              | HTTP 200 status if state was changed successfully.                                                       |

<details>
    <summary>Click to view the sample JSON payload expected by the service.</summary>
<p>

````json
    {
      "action": "start|startPause|pause|resume|stop",
      "flowName": "string",
      "moduleName": "string"
    }
````
 
</p>
</details>

### Change Flow startup type

| Parameter                            | Value                                                                                                                | 
|--------------------------------------|----------------------------------------------------------------------------------------------------------------------|
| Request Method                       | PUT                                                                                                                  |
| Service Context                      | {module-root-context}/rest/moduleControl/startupMode                                                                 |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                                                        |
| Payload                              | A json serialised [ChangeFlowStartupModeDto](src/main/java/org/ikasan/rest/module/dto/ChangeFlowStartupModeDto.java) |
| Returns                              | HTTP 200 status if startup type was changed successfully.                                                            |

<details>
    <summary>Click to view the sample JSON payload expected by the service.</summary>
<p>

````json
    {
      "comment": "This filed is mandatory when startupType=disabled",
      "flowName": "string",
      "moduleName": "string",
      "startupType": "manual|automatic|disabled"
    }
````
 
</p>
</details> 

## Resubmission Service
REST endpoints which allows user to resubmit or ignore excluded events.

### Resubmission Endpoint

| Parameter                            | Value                                                                                                            | 
|--------------------------------------|------------------------------------------------------------------------------------------------------------------|
| Request Method                       | PUT                                                                                                              |
| Service Context                      | {module-root-context}/rest/resubmission                                                                          |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}, or a logged-in session                                                                            |
| Payload                              | A json serialised [ResubmissionRequestDto](src/main/java/org/ikasan/rest/module/dto/ResubmissionRequestDto.java) |
| Returns                              | HTTP 200 status if the exclusion was resubmitted or ignored, 400 for an unknown action, 404 if it failed         |

<details>
    <summary>Click to view the sample JSON payload expected by the service.</summary>
<p>

````json
{
  "action": "resubmit|ignore",
  "errorUri": "string",
  "flowName": "string",
  "moduleName": "string",
  "userName": "string (optional)"
}
````
 
</p>
</details>

The user recorded against the action (in the hospital's actioned exclusions and in the system event) is:
- for a request from a logged-in session (the console): the logged-in user. `userName` is ignored, so a console user
  cannot record an action under someone else's name;
- for any other request, such as HTTP Basic through a service account (the Dashboard): `userName` when given, so the
  Dashboard can record the user it acts for, otherwise the account that sent the request.


## Replay Service
REST endpoints which allows user to replay given recorded event.

### Replay Endpoint

| Parameter                            | Value                                                                                                | 
|--------------------------------------|------------------------------------------------------------------------------------------------------|
| Request Method                       | PUT                                                                                                  |
| Service Context                      | {module-root-context}/rest/replay                                                                    |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                                        |
| Payload                              | A json serialised [ReplayRequestDto](src/main/java/org/ikasan/rest/module/dto/ReplayRequestDto.java) |
| Returns                              | HTTP 200 status if startup type was changed successfully.                                            |

<details>
    <summary>Click to view the sample JSON payload expected by the service.</summary>
<p>

````json
{
  "action": "resubmit|ignore",
  "errorUri": "string",
  "event": "byteArray"
}
````
 
</p>
</details>

## Persistence Service
REST endpoints which allows users to obtain the row count for database tables.
> [!IMPORTANT]
> If the `org.ikasan.persistence.PersistenceAutoConfiguration` has been excluded, then the Persistence Service rest services
> will not be available. This is likely to be the case if a DBMS platform other than H2 has been used by Ikasan. In which
> case an implementation of the `org.ikasan.spec.persistence.service.GeneralDatabaseService` will need to be provided for the
> relevant RDMS.

### GET Table Row Count

| Parameter | Value                                                                                                                                    | 
|--- |------------------------------------------------------------------------------------------------------------------------------------------|
| Request Method | GET                                                                                                                                      |
| Service Context | {module-root-context}/rest/persistence/rowCount/{tableName}                                                                              |
| Requires Path parameter tableName | The name of the table to the row count for.                                                                                              |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                                                                            |
| Returns | HTTP 200 status with below payload. A json serialised [TableRowCountDto](src/main/java/org/ikasan/rest/module/dto/TableRowCountDto.java) |

<details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
    {
      "tableName":"TableName",
      "rowCount":5
    }
````

</p>
</details>

## In Doubt Transaction Service
REST endpoints which allow for the discovery and management of IN_DOUBT database transactions.

> [!IMPORTANT]
> If the `org.ikasan.persistence.InDoubtTransactionAutoConfiguration` has been excluded, then the In Doubt Transaction Service rest services
> will not be available. This is likely to be the case if a DBMS platform other than H2 has been used by Ikasan. In which
> case an implementation of the `org.ikasan.spec.persistence.service.InDoubtTransactionService` will need to be provided for the
> relevant RDMS.

### Get All In Doubt Transactions

| Parameter                            | Value                                                                                                                                                      | 
|--------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Request Method                       | GET                                                                                                                                                        |
| Service Context                      | {module-root-context}/rest/transaction/inDoubt/all                                                                                                         |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                                                                                              |
| Returns                              | HTTP 200 status with below payload. A json serialised List of [InDoubtTransactionDto](src/main/java/org/ikasan/rest/module/dto/InDoubtTransactionDto.java) |

<details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
[
      {
          "transactionName":"TRANS_1",
          "transactionState":"IN_DOUBT"
      },
      {
          "transactionName":"TRANS_2",
          "transactionState":"IN_DOUBT"
      }
]
````

</p>
</details>

### Get In Doubt Transaction By Name

| Parameter                               | Value                                                                                                                                              | 
|-----------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------|
| Request Method                          | GET                                                                                                                                                |
| Service Context                         | {module-root-context}/rest/transaction/inDoubt/get/{transactionName}                                                                               |
| Requires Path parameter transactionName | The name of the transaction we are requesting details of.                                                                                          |
| Requires 'Authorization' HTTP Header    | Basic {TOKEN}                                                                                                                                      |
| Returns                                 | HTTP 200 status with below payload. A json serialised [InDoubtTransactionDto](src/main/java/org/ikasan/rest/module/dto/InDoubtTransactionDto.java) |

<details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
{
  "transactionName":"TRANS_1",
  "transactionState":"IN_DOUBT"
}
````

</p>
</details>

### Commit In Doubt Transaction

| Parameter                               | Value                                                                   | 
|-----------------------------------------|-------------------------------------------------------------------------|
| Request Method                          | PUT                                                                     |
| Service Context                         | {module-root-context}/rest/transaction/inDoubt/commit/{transactionName} |
| Requires Path parameter transactionName | The name of the transaction we are committing.                          |
| Requires 'Authorization' HTTP Header    | Basic {TOKEN}                                                           |
| Returns                                 | HTTP 200 status                                                         |


### Rollback In Doubt Transaction

| Parameter                               | Value                                                                     | 
|-----------------------------------------|---------------------------------------------------------------------------|
| Request Method                          | PUT                                                                       |
| Service Context                         | {module-root-context}/rest/transaction/inDoubt/rollback/{transactionName} |
| Requires Path parameter transactionName | The name of the transaction we are rolling back.                          |
| Requires 'Authorization' HTTP Header    | Basic {TOKEN}                                                             |
| Returns                                 | HTTP 200 status                                                           |

## System Event Service
REST endpoints which allow users to search and query system events.

### GET System Events

| Parameter                            | Value                                                                                               |
|--------------------------------------|-----------------------------------------------------------------------------------------------------|
| Request Method                       | GET                                                                                                 |
| Service Context                      | {module-root-context}/rest/systemEvent/                                                             |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                                       |
| Query Parameters (all optional)      | pageNumber (default: 0), pageSize (default: 25), orderBy (default: timestamp), orderAscending (default: false), subject, action, actor, fromDateTime (epoch milliseconds), untilDateTime (epoch milliseconds) |
| Returns                              | HTTP 200 status with paginated list of system events                                                 |

<details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
{
  "pagedResults": [
    {
      "subject": "moduleA-flowA",
      "action": "Start Flow",
      "actor": "admin",
      "timestamp": "2024-01-15T10:30:00.000Z",
      "expiry": "2024-02-15T10:30:00.000Z"
    }
  ],
  "firstResultIndex": 0,
  "resultSize": 1,
  "lastResultIndex": 1,
  "lastPage": true
}
````

</p>
</details>

**Example Usage:**
```bash
# Get all system events with default pagination
GET /rest/systemEvent/

# Filter by subject and action
GET /rest/systemEvent/?subject=moduleA-flowA&action=Start%20Flow

# Filter by date range (using epoch milliseconds)
# fromDateTime=1704067200000 (2024-01-01T00:00:00 UTC)
# untilDateTime=1706745599000 (2024-01-31T23:59:59 UTC)
GET /rest/systemEvent/?fromDateTime=1704067200000&untilDateTime=1706745599000

# Custom pagination and sorting
GET /rest/systemEvent/?pageNumber=1&pageSize=50&orderBy=action&orderAscending=true
```

## Scheduler Service
REST endpoints which allow users to manage the platform scheduler and trigger scheduled flows.

### GET Scheduler Triggers

| Parameter                            | Value                                                   |
|--------------------------------------|---------------------------------------------------------|
| Request Method                       | GET                                                     |
| Service Context                      | {module-root-context}/rest/scheduler/                   |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                           |
| Returns                              | HTTP 200 status with list of all scheduler triggers     |

<details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
[
  {
    "group": "Group",
    "jobName": "scheduledJob",
    "jobGroup": "DEFAULT",
    "priority": 5,
    "jobKey": {
      "name": "scheduledJob",
      "group": "DEFAULT"
    }
  }
]
````

</p>
</details>

### GET Scheduler Status

| Parameter                            | Value                                                   |
|--------------------------------------|---------------------------------------------------------|
| Request Method                       | GET                                                     |
| Service Context                      | {module-root-context}/rest/scheduler/status             |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                           |
| Returns                              | HTTP 200 status with the scheduler state                |

Returns `{"state": "running"}`, `{"state": "standby"}` or `{"state": "shutdown"}`. Read level.

### POST Stop Scheduler (Standby Mode)

| Parameter                            | Value                                                                                |
|--------------------------------------|--------------------------------------------------------------------------------------|
| Request Method                       | POST                                                                                 |
| Service Context                      | {module-root-context}/rest/scheduler/standby                                         |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                        |
| Returns                              | HTTP 200 status if scheduler was put in standby mode successfully                    |

Puts the platform scheduler in standby mode. When in standby mode, the scheduler will not execute any scheduled jobs until resumed.

### POST Resume Scheduler

| Parameter                            | Value                                                                              |
|--------------------------------------|------------------------------------------------------------------------------------|
| Request Method                       | POST                                                                               |
| Service Context                      | {module-root-context}/rest/scheduler/resume                                        |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                      |
| Returns                              | HTTP 200 status if scheduler was resumed successfully                              |

Resumes the platform scheduler from standby mode. The scheduler will start executing scheduled jobs again.

### GET Trigger Flow Now

| Parameter                            | Value                                                                                        |
|--------------------------------------|----------------------------------------------------------------------------------------------|
| Request Method                       | GET                                                                                          |
| Service Context                      | {module-root-context}/rest/scheduler/{moduleName}/{flowName}/{correlationId}                 |
| Requires Path parameter moduleName   | Module Name                                                                                  |
| Requires Path parameter flowName     | Flow Name                                                                                    |
| Requires Path parameter correlationId| Correlation ID for dashboard instance                                                        |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                                |
| Returns                              | HTTP 200 status if flow was triggered successfully                                           |

Triggers a scheduled flow immediately rather than waiting for the next scheduled execution.

**Example Usage:**
```bash
# Get all scheduler triggers
GET /rest/scheduler/

# Stop the scheduler
POST /rest/scheduler/standby

# Resume the scheduler
POST /rest/scheduler/resume

# Trigger a flow immediately
GET /rest/scheduler/myModule/myScheduledFlow/dashboard-12345
```

## Error Service
REST endpoints which search the errors reported by this module and return one error.

### GET Errors

| Parameter                            | Value                                                                                               |
|--------------------------------------|-----------------------------------------------------------------------------------------------------|
| Request Method                       | GET                                                                                                 |
| Service Context                      | {module-root-context}/rest/error/                                                                   |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}, or a logged-in session                                                               |
| Query Parameters (all optional)      | pageNumber (default: 0), pageSize (default: 20), orderBy (default: timestamp), orderAscending (default: false), flow, componentName, fromDateTime and untilDateTime (`yyyy-MM-dd'T'HH:mm:ss`) |
| Returns                              | HTTP 200 status with a page of errors, or 400 if a date does not follow the format                  |

Only this module's errors are searched. Each error is returned as in "GET Error" below. Errors that a user has
already actioned (those with a `userAction`) are left out of the search, but "GET Error" still returns them.

### GET Error

| Parameter                            | Value                                                                       |
|--------------------------------------|-----------------------------------------------------------------------------|
| Request Method                       | GET                                                                         |
| Service Context                      | {module-root-context}/rest/error/{uri}                                      |
| Requires Path parameter uri          | The `uri` of the error, as returned by the search                           |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}, or a logged-in session                                       |
| Returns                              | HTTP 200 status with the error, or 404 if there is no such error in this module |

`event` is the failed event serialised by the flow, base64 encoded; `eventAsString` is the same event as text.
`harvested` and `harvestedDateTime` say whether, and when, the error was copied out of the module by a harvesting job
(for example to the Dashboard). Errors are housekept after their time to live, and can be deleted once harvested.

<details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
{
  "uri": "-1263782631",
  "moduleName": "myModule",
  "flowName": "myFlow",
  "flowElementName": "myConverter",
  "errorMessage": "Invalid amount",
  "errorDetail": "java.lang.IllegalArgumentException: Invalid amount\n\tat ...",
  "exceptionClass": "java.lang.IllegalArgumentException",
  "action": "ExcludeEvent",
  "eventLifeIdentifier": "event-1",
  "eventRelatedIdentifier": null,
  "event": "rO0ABXQAB3BheWxvYWQ=",
  "eventAsString": "payload",
  "timestamp": 1704067200000,
  "expiry": 1706659200000,
  "userAction": null,
  "actionedBy": null,
  "userActionTimestamp": 0,
  "harvested": true,
  "harvestedDateTime": 1704067260000
}
````

</p>
</details>

### GET Errors by uri

| Parameter                            | Value                                                                                 |
|--------------------------------------|---------------------------------------------------------------------------------------|
| Request Method                       | GET                                                                                   |
| Service Context                      | {module-root-context}/rest/error/uris?uri={uri}&uri={uri}                             |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}, or a logged-in session                                                 |
| Query Parameters                     | uri, repeated, at most 100                                                            |
| Returns                              | HTTP 200 status with a JSON list of errors, or 400 when more than 100 uris are given  |

Fetches the errors of a page of exclusions in one request: an exclusion's `errorUri` is its error's `uri`. Each error
is summarised, without its stack trace or event: `uri`, `moduleName`, `flowName`, `flowElementName` (the component),
`errorMessage`, `exceptionClass`, `action` and `timestamp`. The list follows the order of the uris. Uris with no error
in this module are left out, so the caller can tell which errors the module no longer holds.

## Exclusion Service
REST endpoints which search the events excluded by this module and return one exclusion. Exclusions are resubmitted
or ignored with the Resubmission Service.

### GET Exclusions

| Parameter                            | Value                                                                                               |
|--------------------------------------|-----------------------------------------------------------------------------------------------------|
| Request Method                       | GET                                                                                                 |
| Service Context                      | {module-root-context}/rest/exclusion/                                                               |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}, or a logged-in session                                                               |
| Query Parameters (all optional)      | pageNumber (default: 0), pageSize (default: 20), orderBy (default: timestamp), orderAscending (default: false), flow, identifier, fromDateTime and untilDateTime (`yyyy-MM-dd'T'HH:mm:ss`) |
| Returns                              | HTTP 200 status with a page of exclusions, or 400 if a date does not follow the format              |

Only this module's exclusions are searched. Each exclusion is returned as in "GET Exclusion" below. The exclusion
record does not hold the component that failed, so `componentName` is not a supported filter for exclusions. The
component is on the linked error: an exclusion's `errorUri` is that error's `uri`, so `GET /rest/error/{errorUri}`
returns it as `flowElementName`. To find exclusions by component, search errors by `componentName` and follow their
`uri`. The error may no longer be held, as errors are housekept, and can be deleted once harvested.

### GET Exclusion

| Parameter                            | Value                                                                       |
|--------------------------------------|-----------------------------------------------------------------------------|
| Request Method                       | GET                                                                         |
| Service Context                      | {module-root-context}/rest/exclusion/{errorUri}                             |
| Requires Path parameter errorUri     | The `errorUri` of the exclusion, as returned by the search                  |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}, or a logged-in session                                       |
| Returns                              | HTTP 200 status with the exclusion, or 404 if there is no such exclusion in this module |

`errorUri` is the `uri` of the error that excluded the event (see "GET Error"). `event` is the excluded event serialised
by the flow, base64 encoded. `harvested` and `harvestedDateTime` say whether, and when, the exclusion was copied out of
the module by a harvesting job. An exclusion stays in the module until it is resubmitted or ignored, which removes it.

<details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
{
  "id": 7,
  "errorUri": "-1263782631",
  "moduleName": "myModule",
  "flowName": "myFlow",
  "identifier": "event-1",
  "event": "rO0ABXQAB3BheWxvYWQ=",
  "timestamp": 1704067200000,
  "harvested": false,
  "harvestedDateTime": 0
}
````

</p>
</details>

## Exclusion Action Service
REST endpoints which list what was done to this module's exclusions: which were resubmitted or ignored, by whom and when.
Resubmitting or ignoring an exclusion removes it, and records an action under the same `errorUri`. Actions are
housekept 30 days after they were taken.

### GET Exclusion Actions

| Parameter                            | Value                                                                                               |
|--------------------------------------|-----------------------------------------------------------------------------------------------------|
| Request Method                       | GET                                                                                                 |
| Service Context                      | {module-root-context}/rest/exclusion/action/                                                        |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}, or a logged-in session                                                               |
| Query Parameters (all optional)      | pageNumber (default: 0), pageSize (default: 20), orderBy (timestamp, flowName, errorUri, action or actionedBy; default: timestamp), orderAscending (default: false), flow, action (`re-submitted` or `ignored`), actionedBy, fromDateTime and untilDateTime (`yyyy-MM-dd'T'HH:mm:ss`) |
| Returns                              | HTTP 200 status with a page of actions, without their events, or 400 for a badly formatted date or an unknown orderBy |

<details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
{
  "pagedResults": [
    {
      "errorUri": "-1263782631",
      "moduleName": "myModule",
      "flowName": "myFlow",
      "action": "re-submitted",
      "actionedBy": "operator",
      "timestamp": 1704070800000
    }
  ],
  "firstResultIndex": 0,
  "resultSize": 1,
  "lastResultIndex": 1,
  "lastPage": true
}
````

</p>
</details>

### GET Exclusion Action

| Parameter                            | Value                                                                       |
|--------------------------------------|-----------------------------------------------------------------------------|
| Request Method                       | GET                                                                         |
| Service Context                      | {module-root-context}/rest/exclusion/action/{errorUri}                      |
| Requires Path parameter errorUri     | The `errorUri` of the exclusion that was resubmitted or ignored             |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}, or a logged-in session                                       |
| Returns                              | HTTP 200 status with the action and the event (`event`, base64 encoded), or 404 if no action on that exclusion is held for this module |

## Wiretap Event Service
REST endpoint which returns one wiretap event. The paged search is `GET /rest/wiretap/`.

### GET Wiretap Event

| Parameter                             | Value                                                                       |
|---------------------------------------|-----------------------------------------------------------------------------|
| Request Method                        | GET                                                                         |
| Service Context                       | {module-root-context}/rest/wiretap/event/{identifier}                       |
| Requires Path parameter identifier    | The `identifier` of the event, as returned by the search                    |
| Requires 'Authorization' HTTP Header  | Basic {TOKEN}, or a logged-in session                                       |
| Returns                               | HTTP 200 status with the event and its payload, or 404 if there is no such event in this module |

Events stored by other modules that share the database are not returned. `previousByEventId` and `nextByEventId`, when set,
are the identifiers of the previous and next wiretap records with the same `eventId`.

<details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
{
  "identifier": 42,
  "moduleName": "myModule",
  "flowName": "myFlow",
  "componentName": "myComponent",
  "eventId": "event-1",
  "relatedEventId": null,
  "timestamp": 1704067200000,
  "event": "<payload/>",
  "expiry": 1704672000000,
  "harvested": false,
  "harvestedDateTime": 0,
  "previousByEventId": null,
  "nextByEventId": 43
}
````

</p>
</details>

## User Service
REST endpoint which tells a browser client who is logged in, so it can show only the actions the user may use.

### GET Current User

| Parameter                            | Value                                                            |
|--------------------------------------|------------------------------------------------------------------|
| Request Method                       | GET                                                              |
| Service Context                      | {module-root-context}/rest/user/current                          |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}, or a logged-in session                            |
| Returns                              | HTTP 200 status with the user name and sorted authorities        |

The password and other details of the user are never returned.

````json
{
  "username": "operator",
  "authorities": ["ALL", "WriteBlueConsole"]
}
````

## Log File Service
Lists and downloads the module's log files. Both endpoints need the admin level (see [Authorisation levels](#authorisation-levels)).

Both endpoints use the same rule: a file is listed or downloaded only if it is a regular file under `{user.dir}/logs`,
after symbolic links are resolved, whose name matches the allowed log file name pattern and that is smaller than the
size limit.

| Endpoint | Description |
|---|---|
| `GET /rest/logs/listLogFiles?maxFileSize={bytes}` | Returns a JSON map of file name to path for the files in `{user.dir}/logs` that can be downloaded, or 204 if there are none |
| `GET /rest/logs/downloadLogFile?fullFilePath={path}&maxFileSize={bytes}` | Downloads the file, or returns 403 if it is outside `{user.dir}/logs` or its name is not allowed, 404 if it does not exist, and 413 if it is too large |

Error responses carry a short generic message. The detail (requested path, resolved path, reason) is logged at WARN.
Each successful download is logged at INFO with the user, the resolved path and the size.

### Configuration

| Property | Default | Description |
|---|---|---|
| `ikasan.logs.download.allowed.filename.pattern` | `(application\|h2\|h2-server)\.log(\.\d+([.\-_]\d+)*)?(\.(gz\|zip))?` | Java regular expression that the file name (not the path) must match in full. The default allows `application.log`, `h2.log` and `h2-server.log` and their rolled files (see below). A value replaces the default; a blank value keeps it |
| `ikasan.logs.download.max.file.size` | `104857600` (100 MB) | Largest file, in bytes, that can be listed or downloaded. The `maxFileSize` request parameter can only lower it |

The pattern is not a security boundary: whatever it allows, files only ever come from `{user.dir}/logs`. Even so, keep it
as narrow as you need. Logs can contain message payloads, so check your retention and need-to-know rules before widening
it. A WARN is logged at startup when the default is overridden, and an invalid regular expression stops the module from
starting.

#### Rolled log files
The default pattern allows `application.log`, `h2.log` and `h2-server.log`, each optionally followed by a numeric
rollover suffix (`.1`, `.2026-12-02`, `.2026-12-02.0`) and `.gz` or `.zip`. It matches the rolled files of the
`logback-spring.xml` that Ikasan modules ship with (`application.log.%d.%i.gz`, for example
`application.log.2026-12-02.0.gz`). Other rolling schemes, such as `application.log.%d.%i.log.gz` or Log4j2's
`application-2026-12-02-1.log.gz`, need their own pattern.

#### Setting the pattern
How to write the pattern depends on where it is set. The examples below restrict downloads to the current log files
only, without their rolled files:

- `application.properties`: double each backslash, as the properties format reads a single backslash as an escape.
  A single `\.` would become `.`, which matches any character.
  ```properties
  ikasan.logs.download.allowed.filename.pattern=(application|h2|h2-server)\\.log
  ```
- `application.yml`: use single quotes, which keep backslashes as they are (in double quotes, double each backslash).
  ```yaml
  ikasan:
    logs:
      download:
        allowed:
          filename:
            pattern: '(application|h2|h2-server)\.log'
  ```
- Environment variable: `IKASAN_LOGS_DOWNLOAD_ALLOWED_FILENAME_PATTERN`, with the pattern as it is. Quote it in the
  shell so that the shell does not interpret the backslashes, brackets or `|`.
  ```bash
  export IKASAN_LOGS_DOWNLOAD_ALLOWED_FILENAME_PATTERN='(application|h2|h2-server)\.log'
  ```

## Module Version Service
REST endpoints which allows users to obtain the row count for database tables.

### GET Module Version Details

| Parameter | Value                                                                                                                                        | 
|--- |----------------------------------------------------------------------------------------------------------------------------------------------|
| Request Method | GET                                                                                                                                          |
| Service Context | {module-root-context}/rest/module/version/info                                                                                               |
| Requires 'Authorization' HTTP Header | Basic {TOKEN}                                                                                                                                |
| Returns | HTTP 200 status with below payload. A json serialised [BuildPropertiesDto](src/main/java/org/ikasan/rest/module/dto/BuildPropertiesDto.java) |

> [!NOTE]
> The build-info goal must be included in the spring-boot-maven-plugin of the pom.xml of your jar module for this service to work.
> ````xml
>   <plugin>
>        <groupId>org.springframework.boot</groupId>
>        <artifactId>spring-boot-maven-plugin</artifactId>
>        <version>${version.org.springboot}</version>
>        <executions>
>            <execution>
>               <goals>
>                    <goal>repackage</goal>
>                    <goal>build-info</goal>
>                </goals>
>            </execution>
>        </executions>
>    </plugin>
> ````


<details>
    <summary>Click to view the sample JSON payload provided by the service.</summary>
<p>

````json
{
  "group": "com.sample",
  "artifact": "jms-im",
  "name": "jms-im Integration Module",
  "version": "1.0.0-SNAPSHOT",
  "buildTimestamp": 1724140328341,
  "ikasanVersion": "3.3.5-SNAPSHOT"
}
````

</p>
</details>
