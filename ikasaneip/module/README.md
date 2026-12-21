[../](../../README.md)

# Ikasan Module

`ikasan-module` holds the module runtime: `SimpleModule`, `AbstractModule`, the services that start and stop a
module's flows, and the startup control that decides which flows start with the module.

This page explains how to set flows' **startup types**, **wiretap triggers** and **log triggers** from the module's
application properties, so they are the same every time the module starts and in every environment, without setting them one by
one in the [web console](../webconsole/docs/console-guide.md) or the
[dashboard](../visualisation/dashboard/startup-control-management.md).

## Contents

1. [How it works](#how-it-works)
2. [Flow startup types](#flow-startup-types)
3. [Wiretap triggers](#wiretap-triggers)
4. [Log triggers](#log-triggers)
5. [Examples](#examples)
6. [Things to watch for](#things-to-watch-for)
7. [Checking what happened](#checking-what-happened)

## How it works

These settings are read when the module is activated, which happens when the module starts. Nothing is checked or
changed while the module is running, so a change to the properties takes effect at the next start.

At activation the module does these steps in this order:

1. **Wiretap triggers:** if `ikasan.module.activator.wiretap.deleteAllTriggers=true`, deletes every wiretap trigger of the module. Then
   adds, updates or deletes each trigger listed in `ikasan.module.activator.wiretap.triggers`.
2. **Log triggers:** if `ikasan.module.activator.wiretap.deleteAllLogTriggers=true`, deletes every log trigger of the
   module. Then adds or deletes each trigger listed in `ikasan.module.activator.wiretap.logTriggers`.
3. **Delete startup types:** if `ikasan.module.activator.startup.type.deleteAll=true`, deletes every saved startup type of the module.
4. **Set startup types:** for each flow, works out its startup type from the properties, saves it, and then starts
   the flow if its startup type is `AUTOMATIC`.

Startup types, wiretap triggers and log triggers are kept in the module's database, as they are when they are set in the console or
the dashboard. The properties only decide what is saved at start; the console and the dashboard still show and
change the saved values in the usual way.

If none of these properties is set, the module behaves as before: saved values are used, and a flow that has no
saved startup type is `MANUAL`.

## Flow startup types

Prefix: `ikasan.module.activator.startup.type`

| Property | Value | What it does |
|---|---|---|
| `defaultStartupType` | `AUTOMATIC`, `MANUAL` or `DISABLED` | Startup type for every flow that has no entry of its own in `flowStartupTypes`. Its comment is "Startup Type set on Module Initialisation". |
| `flowStartupTypes[n]` | `<flow name>,<startup type>[,<comment>]` | Startup type, and optionally a comment, for one flow. Number the entries from `[0]`. An entry here wins over `defaultStartupType`. |
| `flowsNotToSet` | Flow names, separated by commas | Flows the properties must leave alone. Their saved startup type is kept, or they are `MANUAL` if none is saved. |
| `allowDbOverwrite` | `true` or `false` (default `false`) | Whether the properties replace a startup type that is already saved in the database. |
| `deleteAll` | `true` or `false` (default `false`) | Deletes every saved startup type of the module before the startup types are set. Use with care. |

`flowStartupTypes` and `flowsNotToSet` take the flow name exactly as it is given in the module's code, for example in
`getFlowBuilder("My Flow")`.

### When a saved value is replaced

The properties apply only when `defaultStartupType` or at least one `flowStartupTypes` entry is set. For each flow:

| The flow | What happens |
|---|---|
| Is listed in `flowsNotToSet` | Nothing. Its saved startup type, or `MANUAL`, is used. |
| Has no saved startup type (for example, a new flow or a new database) | The startup type from the properties is saved. |
| Has a saved startup type and `allowDbOverwrite` is not `true` | Nothing. The saved startup type is used, so a change made in the console or the dashboard is kept. |
| Has a saved startup type and `allowDbOverwrite=true` | The startup type from the properties is saved over it, at every start. A change made in the console or the dashboard lasts only until the next start. |

When `deleteAll=true`, every flow has no saved startup type by step 3, so the properties are applied to all flows not
in `flowsNotToSet` at every start, as with `allowDbOverwrite=true`. Flows in `flowsNotToSet` are then `MANUAL`.

## Wiretap triggers

Prefix: `ikasan.module.activator.wiretap`

| Property | Value | What it does |
|---|---|---|
| `triggers[n]` | `<flow name>,<before or after>,<component name>,<time to live>[,<action>]` | Adds, updates or deletes one wiretap trigger. Number the entries from `[0]`. |
| `deleteAllTriggers` | `true` or `false` (default `false`) | Deletes every wiretap trigger of the module before the `triggers` entries are applied. Use with care. |

The fields of a `triggers` entry:

| Field | Value |
|---|---|
| Flow name | The flow's name, as given in the module's code. |
| `before` or `after` | Whether the event is stored before or after the component handles it. Any case. |
| Component name | The component's name, as given in the module's code, for example in `.consumer("JMS Consumer", ...)`. |
| Time to live | How long each stored event is kept, in **minutes**, for example `720` for 12 hours or `10080` for a week. |
| Action (optional) | `INSERT` (the default), `UPDATE` or `DELETE`. Any case. |

A trigger is found by its flow, component and `before` or `after`. The actions do this:

| Action | The trigger does not exist | The trigger exists |
|---|---|---|
| `INSERT` | It is created. | Nothing; a warning is logged. The time to live is **not** changed. |
| `UPDATE` | Nothing; a warning is logged. | Its time to live is changed. |
| `DELETE` | Nothing; a warning is logged. | It is deleted. Events it already stored stay until they expire. |

These are the same wiretap triggers as **Wiretap before** and **Wiretap after** in the console. `triggers` and
`deleteAllTriggers` do not touch the console's **Log before** and **Log after** triggers; those are set with
[`logTriggers`](#log-triggers).

When the module reports to a dashboard, each trigger the properties add or update is also sent to the dashboard. If
that fails, the error is logged and the module carries on starting.

## Log triggers

Prefix: `ikasan.module.activator.wiretap`

A log trigger writes each event that passes the component to the module log, at INFO, with its identifier, related
identifier, timestamp and payload. Nothing is stored, so it has no time to live. These are the console's **Log before**
and **Log after** triggers. They are useful to see an event that makes a flow fail and roll back, which a wiretap
trigger in the same transaction would not keep.

| Property | Value | What it does |
|---|---|---|
| `logTriggers[n]` | `<flow name>,<before or after>,<component name>[,<action>]` | Adds or deletes one log trigger. Number the entries from `[0]`. |
| `deleteAllLogTriggers` | `true` or `false` (default `false`) | Deletes every log trigger of the module before the `logTriggers` entries are applied. Wiretap triggers are left alone. |

The flow name, `before` or `after` and component name are as for [wiretap triggers](#wiretap-triggers). Spaces
around every field are trimmed, and the action may be in any case:

| Action | The trigger does not exist | The trigger exists |
|---|---|---|
| `INSERT` (the default) | It is created. | Nothing; a warning is logged. |
| `DELETE` | Nothing; a warning is logged. | It is deleted. |
| `UPDATE` | Nothing; a warning is logged. | Nothing; a warning is logged. A log trigger has nothing to update. |

A component can have a log trigger and a wiretap trigger in the same place: each list only looks at its own kind.

## Examples

### All flows automatic, except a few

```properties
ikasan.module.activator.startup.type.defaultStartupType=AUTOMATIC
ikasan.module.activator.startup.type.flowStartupTypes[0]=Orders Flow,DISABLED,Waiting for the new endpoint
ikasan.module.activator.startup.type.flowStartupTypes[1]=Month End Flow,MANUAL,Start by hand at month end
ikasan.module.activator.startup.type.flowsNotToSet=Replay Flow
```

On a new database, every flow is `AUTOMATIC` except `Orders Flow` (`DISABLED`), `Month End Flow` (`MANUAL`) and
`Replay Flow` (left alone, so `MANUAL`). Flows that already have a saved startup type keep it, because
`allowDbOverwrite` is not set.

### The properties always win

```properties
ikasan.module.activator.startup.type.defaultStartupType=AUTOMATIC
ikasan.module.activator.startup.type.allowDbOverwrite=true
```

Every flow is `AUTOMATIC` after each start, whatever was saved before. A flow disabled in the console is enabled
again at the next start, so only use this when the properties are meant to be the one place startup types are set.

### The same wiretaps in every environment

```properties
ikasan.module.activator.wiretap.triggers[0]=Orders Flow,before,Orders Consumer,720
ikasan.module.activator.wiretap.triggers[1]=Orders Flow,after,Orders Converter,720
```

Each start creates the two triggers if they are missing and leaves them alone if they are there. To change the time
to live of a trigger that already exists, use `UPDATE`:

```properties
ikasan.module.activator.wiretap.triggers[0]=Orders Flow,before,Orders Consumer,1440,UPDATE
```

To remove it, use `DELETE`. Leave the entry in place until every environment has started once with it, then take it
out:

```properties
ikasan.module.activator.wiretap.triggers[0]=Orders Flow,before,Orders Consumer,1440,DELETE
```

### Log the events going in and out of a flow

```properties
ikasan.module.activator.wiretap.logTriggers[0]=Orders Flow,after,Orders Consumer
ikasan.module.activator.wiretap.logTriggers[1]=Orders Flow,before,Orders Producer
```

Each start creates the two log triggers if they are missing. To remove one, change its entry to end with `,DELETE`
and leave it in place until every environment has started once with it.

### Start again from the properties only

```properties
ikasan.module.activator.wiretap.deleteAllTriggers=true
ikasan.module.activator.wiretap.triggers[0]=Orders Flow,before,Orders Consumer,720
```

At each start, every wiretap trigger is deleted and only those listed are created again. Triggers added in the console
last only until the next start.

### In a YAML file

```yaml
ikasan:
  module:
    activator:
      startup:
        type:
          defaultStartupType: AUTOMATIC
          flowStartupTypes:
            - "Orders Flow,DISABLED,Waiting for the new endpoint"
          flowsNotToSet: Replay Flow
      wiretap:
        triggers:
          - "Orders Flow,before,Orders Consumer,720"
        logTriggers:
          - "Orders Flow,after,Orders Consumer"
```

The archetypes in [developer/mvn-archetype](../developer/mvn-archetype/Readme.md) put a commented-out example of
these properties, using the generated module's own flows, at the end of `application.properties`.

## Things to watch for

- **`deleteAll`, `deleteAllTriggers` and `deleteAllLogTriggers` run at every start** while they are `true`. They are not one-off actions:
  set them back to `false`, or remove them, once they have done their job, unless that is what you want.
- **Write startup types in upper case with no spaces around the commas** in `flowStartupTypes`, for example
  `Orders Flow,DISABLED,Not yet`. The flow name and startup type are not trimmed, and `Disabled` or `, DISABLED` is not
  understood: the module fails to start with an error about binding `ikasan.module.activator.startup.type`. In
  `triggers` entries, spaces around the first four fields are trimmed, but not before the action: write `,UPDATE`,
  not `, UPDATE`.
- **A comma cannot be used inside a flow name, component name or comment**, because the comma separates the fields.
  In `flowStartupTypes`, anything after a third comma is dropped from the comment.
- **A `triggers` entry needs all four fields up to the time to live.** With fewer, the module fails to start.
  A `logTriggers` entry has three fields and an optional action; a time to live, or any other fourth field that is not
  an action, also stops the module from starting. A value
  other than `before` or `after` gives an error when the module is activated.
- **Names must match exactly**, including case and spaces. An entry for a flow or component that does not exist does
  nothing for startup types; for wiretap triggers, `INSERT` creates a trigger that never fires.
- **`INSERT` does not change an existing trigger.** Changing the time to live in an `INSERT` entry has no effect on a
  trigger that is already there; use `UPDATE`.
- Each `[n]` must be unique within its list. When a profile or another properties file sets the same list, Spring
  Boot uses the whole list from the file that wins, not a mix of both.

## Checking what happened

The module logs what it does at start. Look for these messages from `BulkStartupTypeSetupService` and
`WiretapTriggerSetupService`:

| Message | Level |
|---|---|
| `Flow [<flow>] will have startup type set to [<type>]` | INFO |
| `!! Deleting all flows startup type controls on module [<module>] !!` | WARN |
| `INSERTING Wiretap Trigger [...] for module [<module>]` | INFO |
| `NOT INSERTING Wiretap Trigger [...] as alreay exists in db for module [<module>]` | WARN |
| `UPDATING Wiretap trigger [...]` / `NOT UPDATING Wiretap Trigger [...]` | WARN |
| `DELETING Wiretap trigger [...]` / `NOT DELETING Wiretap Trigger config [...]` | WARN |
| `!! Deleting all wiretap triggers on module [<module>] !!` | WARN |
| `INSERTING Log Trigger [...] for module [<module>]` | INFO |
| `NOT INSERTING Log Trigger [...]`, `DELETING Log Trigger [...]`, `NOT DELETING Log Trigger [...]`, `NOT UPDATING Log Trigger [...]` | WARN |
| `!! Deleting all log triggers on module [<module>] !!` | WARN |

The result is also shown in the console: each flow's startup type is on the
[Modules page](../webconsole/docs/console-guide.md#3-modules-page), and each component's triggers are on its
[Component page](../webconsole/docs/console-guide.md#wiretap-triggers).

This feature was added in Ikasan 3.3.0 (IKASAN-2136). Log triggers were added in Ikasan 5.2.1 (IKASAN-2858).
