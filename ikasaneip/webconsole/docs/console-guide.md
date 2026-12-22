# Ikasan module console: user guide

Every Ikasan integration module comes with a browser console. Use it to see the module's flows and components, start
and stop flows, change configuration, capture events with wiretaps, look at errors, resubmit or ignore excluded
events, and look at system events and the scheduler.

The console reads and changes everything through the module's [REST API](../../rest/rest-module/readme.md). A user
can only see and do what the REST API allows them.

This guide replaces the 2014 *Ikasan Management Console Guide* (a Word document), which described the JSP console.
To upgrade from that console, see the [upgrade notes](../../../UpgradePath.md).

## Contents

1. [Opening the console](#1-opening-the-console)
2. [Users and what they can do](#2-users-and-what-they-can-do)
3. [Flows page](#3-flows-page)
4. [Flow page](#4-flow-page)
5. [Component page](#5-component-page)
6. [Wiretap events](#6-wiretap-events)
7. [Errors](#7-errors)
8. [Exclusions](#8-exclusions)
9. [System events](#9-system-events)
10. [Scheduler](#10-scheduler)
11. [REST API](#11-rest-api)
12. [Settings](#12-settings)
13. [Not in the console](#13-not-in-the-console)

## 1. Opening the console

The console is at the root of the module's context path. For a module with
`server.servlet.context-path=/my-module` on host `foo`, port 8080, open:

```
http://foo:8080/my-module/
```

You are asked to log in, then taken to the [Flows page](#3-flows-page).

![Login page](images/console-login.png)

The console's addresses, below the context path:

| Address | Page |
|---|---|
| `/` | Opens `/flows` |
| `/login` | Login page |
| `/flows` | The module and its flows; `?flow=` shows a flow, `?flow=&element=` one of its components |
| `/modules` | The Flows page's address until Ikasan 5.2.1: opens `/flows` with the same query |
| `/wiretap` | Wiretap event search; `?event=` shows one event |
| `/errors` | Error search; `?error=` shows one error |
| `/exclusions` | Exclusion search; `?exclusion=` shows one exclusion. `?tab=actioned` searches what was resubmitted or ignored, and `?tab=actioned&exclusion=` shows one of those |
| `/system-events` | System event search |
| `/scheduler` | Scheduler state and triggers |

Search pages keep the search in the address, so you can bookmark a search or send it to someone.

**Log out** is at the top right. If your session ends, for example after a period without activity, the next thing
you do takes you back to the login page.

## 2. Users and what they can do

You log in with a user name and password held by the module. Users are stored in the module's database, or checked
against the Ikasan Dashboard when the module is set up to authenticate through it.

A new module has one user, `admin` with password `admin`, who has every authority. Change that password, or disable
the user, before the module is used in earnest. The console has no pages for managing users (see
[Not in the console](#13-not-in-the-console)).

What a user can do depends on their authorities. The console hides what a user cannot use, and the module refuses it
anyway.

| Level | Authorities | In the console |
|---|---|---|
| read | `ReadBlueConsole` (and every authority below) | See every page. The header shows a **read only** badge. |
| write | `WriteBlueConsole`, `WebServiceAdmin`, `ALL` | Also: start, stop, pause and resume flows; change startup types; save and delete configuration; add and delete wiretap triggers; resubmit and ignore exclusions; put the scheduler in standby and resume it. |
| admin | `WebServiceAdmin`, `ALL` | Also: activate and deactivate the module. |

A user who can log in but has none of these authorities sees a **No access** message instead of the pages.

The [REST API readme](../../rest/rest-module/readme.md#authorisation-levels) lists the level of every endpoint.

## 3. Flows page

**Flows** shows the module and its flows. This is the page you land on after logging in.

![Flows page](images/console-flows.png)

- **Module:** its name, description and version. Admin-level users also see whether the module is activated, with a
  button to activate or deactivate it. Deactivating asks you to confirm first; the module's flows stop until it is
  activated again.
- **Flows:** each flow with its consumer type, state, when it entered that state (**Since**) and startup type.
  Write-level users get buttons for the actions the flow's state allows, and can tick several flows to act on them
  together (see [Acting on several flows](#acting-on-several-flows)). Select a flow's name to open its
  [Flow page](#4-flow-page).

| State | Meaning | Actions offered |
|---|---|---|
| `running` | The consumer is taking events. | Pause, Stop |
| `recovering` | The flow hit an error and is retrying, as its exception rules say. | Pause, Stop |
| `paused` | The consumer is stopped; everything else stays up. | Resume, Stop |
| `stopped` | The flow is not running. | Start, Start paused |
| `stoppedInError` | The flow could not start, or hit an error it cannot recover from. | Start, Start paused |

**Start paused** starts everything except the consumer, so no events are taken until you resume the flow.

After every change, the page reloads and shows a short message at the top, such as "Scheduled Flow started.". The
state shown is read again from the module. A flow's state can take a moment to change; reload the page to see it.

**Since** is the time, in your browser's time zone, at which the flow entered its current state, whether a user
changed it or the flow did so itself, for example when it starts recovering from an error. The module keeps this time
in memory only: after the module restarts, a flow that has not changed state since shows when the module created it.

### Acting on several flows

Write-level users can tick flows in the first column of the **Flows** table, or tick the box in its heading to
select them all. The heading box shows as partly ticked when only some flows are selected. Once a flow is ticked, a
bar above the table shows how many are selected, for example "2 of 12 flows selected", and offers:

- **Start**, **Start paused**, **Pause**, **Resume** and **Stop**. Each acts on the selected flows whose state allows
  it, by the same rules as the table above. Flows in another state are skipped, and the message after the reload names
  them. A button is greyed out when none of the selected flows allows it; hover over it to see how many it will act on.
  No action asks you to confirm first, as for a single flow.
- **Startup type**, with a comment and a **Set startup type** button, sets the startup type of every selected flow. The
  comment is saved on every selected flow, replacing its comment. **Disabled** needs a comment, and asks you to confirm
  before it is saved.

The flows are changed one at a time, in the order of the table, each as if you had changed it on its own: each change
is recorded under your name. If some flows cannot be changed, the others still are; the page then names the ones that
failed, with the reason, in a red banner. The flows stay selected after the page reloads, so you can follow one action
with another, for example set the startup type of a group of flows and then start them.

## 4. Flow page

Opened from a flow's name. Its heading shows, on one line, the flow's name, its state, since when it has been in that
state and, for write-level users, the buttons for the actions the state allows. Below are its description, startup
type, components and its own configuration.

![Flow page](images/console-flow.png)

- **Startup type** (open the section to change it) decides what happens when the module starts:
  - **Manual:** the flow stays stopped until someone starts it.
  - **Automatic:** the flow starts with the module.
  - **Disabled:** nobody can start the flow until its startup type is changed. You must give a comment when you
    disable a flow, so others can see why; the comment is shown in this section.

  Startup types can also be set for many flows at once from the module's properties when it starts; see
  [Flow startup types](../../module/README.md#flow-startup-types).
- **Components** lists the flow's components in the order events pass through them, starting with the consumer.
  Each component shows its type, the component that comes next (a router lists each of its routes), any wiretap
  triggers, and whether it has its own configuration. Select a component's name to open its
  [Component page](#5-component-page).
- **Flow configuration** holds the flow's own settings. It works like a component's configuration.

## 5. Component page

Opened from a component's name on the Flow page.

![Component page](images/console-component.png)

From the top:

- **Where it sits:** its step in the flow, its implementation class, the components before and after it, and its wiretap triggers.
- **Wiretap triggers** (see below).
- **Invoker configuration:** how the flow calls the component. Every component has one:
  - `captureMetrics` records timings for each event;
  - `snapEvent` copies the event before the call, so the event is not changed if the call fails;
  - `dynamicConfiguration` reloads the component's configuration before every event and saves it after, instead of
    only when the flow starts.
- **Component configuration:** shown only for components that have their own configuration (the developer made them
  a `ConfiguredResource`).

### Configuration

Each configuration has a **configuration id**. Components that share an id share their configuration: changing it
on one changes it for all of them.

The badge next to the heading says where the values come from:

- **not stored:** the values the component was built with. Nothing is in the database yet.
- **stored:** the values were saved in the database and override the built-in ones.
- **partly stored:** some parameters are in the database, others are not.

To change the configuration, edit the fields and select **Save** (write level). Saving a configuration that is not
stored stores it. Lists are edited as one text item per row, and maps as key and value rows; **Add entry** adds a
row. The browser checks the values before sending them: no empty list items, no missing or repeated keys, and whole
numbers in number fields. If the module refuses a change, the page keeps what you entered and shows the error.

**Delete stored configuration**, shown only when something is stored, removes the stored values after you confirm,
so the component goes back to the values it was built with.

A flow reads its components' configuration when it starts. **Stop and start the flow to use a changed
configuration**, unless the component's invoker configuration has `dynamicConfiguration` on.

The values of masked parameters, such as passwords, are shown on this page to every user who can open it.

### Wiretap triggers

A trigger copies each event as it passes the component. A component can have up to four:

| Trigger | What it does |
|---|---|
| Log before / Log after | Writes each event to the module log. Useful to see an event that makes the flow fail and roll back. |
| Wiretap before / Wiretap after | Stores each event in the module's database for 720 minutes (12 hours). The stored events are under [Wiretap events](#6-wiretap-events). |

Each **Add …** button is shown only while the component does not have that trigger. A trigger works from the moment
it is created and stops when it is deleted; the flow does not need restarting. Deleting a trigger asks you to confirm
first. It does not delete events already stored; they stay until they expire.

Wiretap and log triggers can also be created and deleted from the module's properties when it starts, so they are
the same in every environment; see [Wiretap triggers](../../module/README.md#wiretap-triggers) and
[Log triggers](../../module/README.md#log-triggers) in the module README.

A wiretap stores the event in the same transaction as the flow's work, when the flow is transactional. If you find a
wiretap event, the flow completed the transaction it was in.

## 6. Wiretap events

**Wiretap events** searches the events stored by wiretap triggers.

![Wiretap event search](images/console-wiretap.png)

Search by any of:

- **Flow** and **Component**;
- **Event id**: the event's life identifier, the same in every copy of one event as it goes through the module;
- **Payload id**;
- **Payload contains**: text in the event. Searching the payload is slower than the other fields, so combine it with
  some of them. Put `%` in the text to match anything there, for example `%first%second%`;
- **From** and **Until**.

Results are newest first, 20, 50 or 100 a page, with **Previous** and **Next**. Select an event's id to open it.

![Wiretap event](images/console-wiretap-event.png)

The event page shows where and when the event was captured, when it expires, and its payload. JSON and XML payloads
are indented for reading; **Show as stored** shows the payload exactly as it was stored. **Search results** takes you
back to the same search.

Expired events are removed by the module's scheduled housekeeping.

## 7. Errors

**Errors** searches the errors the module has recorded: each time a flow fails on an event, the module stores the
exception, where it happened and, usually, the event.

![Error search](images/console-errors.png)

Search by **Flow**, **Component**, **From** and **Until**. Results are newest first, a page at a time, and show the
error's flow and component, its message (long messages are shortened; point at one to see all of it), the
exception's class, the **action** the flow's exception rules took, and whether the error has been **harvested**.

| Action | Meaning |
|---|---|
| `Stop` | The flow stopped in error. |
| `Retry (delay=…, maxRetries=…)`, `ScheduledRetry (cronExpression=…, maxRetries=…)` | The flow went into `recovering` and retries the event as shown. |
| `ExcludeEvent` | The event was taken out of the flow and stored as an exclusion (see [Exclusions](#8-exclusions)). |
| `Ignore` | The error was recorded and the flow carried on. |

The search leaves out errors that have been marked as dealt with by a user. The console does not mark errors; other
tools that manage the module's errors can. Such an error can still be opened by its address.

Select an error's time to open it.

![Error](images/console-error.png)

The error page shows the message, the exception, the flow and component (linked to their pages under
[Flows](#3-flows-page)), when it happened and when it expires, the action, the event's id, and whether and when it
was harvested. **Stack trace** opens the full stack trace. **Event** shows the event as it was when the error happened,
indented for reading as on the wiretap event page, or says that no event was recorded.

When the action was `ExcludeEvent`, an **Exclusion** section says what became of the excluded event:

- it is still excluded, and waits to be resubmitted or ignored, with a link to the exclusion;
- it was resubmitted or ignored, by whom and when, with a link to what was done;
- the module no longer holds either.

Errors expire and are removed by the module's scheduled housekeeping. A module can also be set up to delete errors as
soon as they are harvested.

### Harvested

A module that is looked after by an Ikasan Dashboard has its errors and exclusions copied to the Dashboard regularly,
on the module's harvesting schedule. This is called harvesting. A harvested error or exclusion says **Yes**, with the
time it was copied. The module keeps its own copy until it expires; the Dashboard keeps its copy.

## 8. Exclusions

When a flow's exception rules exclude an event, the event is taken out of the flow so the flow can carry on with the
next one. The event is stored as an **exclusion**, linked to the error that excluded it. An exclusion stays in the
module until somebody decides what to do with it:

- **Resubmit** sends the event back into the flow, to be processed again;
- **Ignore** drops the event: it is not processed.

Either way the exclusion is removed, and what was done, by whom and when is kept for 30 days under the **Actioned**
tab. An exclusion is resubmitted or ignored only once. If a resubmitted event fails again, the flow records a new error,
and, if the event is excluded again, a new exclusion.

### Exclusions tab

![Exclusion search](images/console-exclusions.png)

Search by **Flow**, **Event id** (exact match), **From** and **Until**. Results are newest first and show when the
event was excluded, the flow, the component and error message from the error that excluded it, the event id, and
whether the exclusion has been [harvested](#harvested). If the module no longer holds the error, the row says so.

To find the exclusions of one component, search for its errors on the [Errors](#7-errors) page and follow the link
from an error to its exclusion.

Select an exclusion's time to open it.

![Exclusion](images/console-exclusion.png)

The exclusion page shows the exclusion, its error (with a link to the error page, which has the stack trace and the
event), and **Resubmit or ignore**:

- Write-level users get **Resubmit** and **Ignore**. Each asks you to confirm first. When it is done, the page shows
  what was done, under the Actioned tab, with a message such as "The event was resubmitted.". If the module refuses,
  the page stays and shows why; for example, an event cannot be resubmitted while its flow is stopped.
- Read-level users see that resubmitting or ignoring needs the write level.
- A **harvested** exclusion has no buttons. It must be resubmitted or ignored from the Dashboard, so that the
  Dashboard knows what was done with it: the Dashboard is not told about what is done in the module's console.

Resubmitting needs a flow that can take events back (a flow with a resubmission service, usually provided by its
consumer), and the flow must be running or paused. Otherwise the module refuses, and the page says why.

The user recorded for a resubmit or ignore, on the Actioned tab and in the [system events](#9-system-events), is the
user logged in to the console.

#### Resubmitting or ignoring several exclusions

Write-level users can tick exclusions in the first column of the search results, or tick the box in its heading to
select every exclusion on the page. Harvested exclusions cannot be ticked. To act on more exclusions at once, show 100
results a page; results are newest first, so the oldest exclusions are on the last page.

Once an exclusion is ticked, a bar above the results shows how many are selected and offers **Resubmit** and
**Ignore**. Each asks you to confirm first, then:

- The selected exclusions are processed **oldest first**, by when each was excluded, whatever order the page shows
  them in. Each is sent only once the one before it has finished, so resubmitted events reach the flow in the order
  they were first excluded.
- If one is refused, for example because its flow is stopped, a box names the event and gives the reason. Choose
  **Skip and continue** to leave it and go on with the next, **Retry** to send it again, for example after starting
  its flow, or **Stop** to leave it and every exclusion after it as they are. Pressing Escape also stops.
- At the end the search reloads with one message, such as "Resubmitted 3 events, oldest first: ...". Events that were
  skipped, or where you stopped, are named in the message, with the reasons in a red banner. Those exclusions are still
  in the results; the others have moved to the Actioned tab.

Each exclusion is resubmitted or ignored as if you had done it on its own, so each is recorded under your name on the
Actioned tab and in the system events.

### Actioned tab

![Actioned exclusions](images/console-actioned.png)

Lists exclusions that were resubmitted or ignored in the last 30 days, newest first. Search by **Flow**, **Action**
(resubmitted or ignored), **Actioned by** (exact match), **From** and **Until**. Select a time to see what was done,
by whom and when, with links to the flow and the error.

## 9. System events

**System events** is the module's audit log: who started or stopped a flow, changed a configuration, created a
trigger, and so on.

![System events](images/console-system-events.png)

Search by **Subject**, **Action** and **User** (each must match exactly) and by **From** and **Until**. Results are
newest first, a page at a time.

System events expire and are removed by the module's scheduled housekeeping.

## 10. Scheduler

**Scheduler** shows the module's scheduler: whether it is running, in standby or shut down, and its triggers with
their schedule, next run and previous run. Scheduled consumers, harvesting and housekeeping all run from this
scheduler.

![Scheduler](images/console-scheduler.png)

Write-level users can **put the scheduler in standby**, after confirming, and **resume** it. Standby stops every
trigger in this module's scheduler, including scheduled flows, harvesting and housekeeping, until it is resumed.

## 11. REST API

**REST API**, the last item in the navigation, opens the module's Swagger UI page in a new tab. It lists every REST
endpoint with its parameters and responses. It is shown unless the module turns Swagger UI off (see
[Settings](#12-settings)).

Swagger UI's requests use your console session, so every endpoint you have the rights for works there with
**Try it out**, including the ones that change something: Swagger UI sends the CSRF token from the `XSRF-TOKEN`
cookie. To call the API as another user, click **Authorize** and enter that user's name and password. See
[Swagger UI](../../rest/rest-module/readme.md#swagger-ui) in the REST API readme.

## 12. Settings

Module properties that change the console:

| Property | Effect |
|---|---|
| `server.servlet.context-path` | Where the console is, for example `/my-module`. |
| `server.servlet.session.cookie.secure=true` | Send the session cookie over HTTPS only. Set it when the module is served over HTTPS. |
| `server.servlet.session.cookie.same-site` | The session cookie's `SameSite` setting. Ikasan uses `Lax` unless this is set. |
| `server.servlet.session.timeout` | How long a session lasts without activity. |
| `springdoc.swagger-ui.path` | The Swagger UI address the **REST API** link opens. Default `/swagger-ui.html`. |
| `springdoc.swagger-ui.enabled=false` | Turns Swagger UI off, and the **REST API** link with it. |
| `ikasan.additional.unsecured.endpoint` | Extra addresses that need no login, for a module's own pages. |

## 13. Not in the console

These were in the JSP console and are not in this one:

- **User management** (create, delete, enable, disable, change password, grant and revoke authorities). Manage users
  with the Ikasan Dashboard, or in the module's security tables.
- **Wiretap and system event housekeeping buttons.** The scheduled housekeeping jobs still remove expired events.
- **A flow element's invoker type**, which the REST API does not return.
