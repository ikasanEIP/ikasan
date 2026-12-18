# IKASAN-2852: group actions on flows in the web console (plan)

Status: **implemented** with the recommended decisions (D6: only Disabled asks first). Fix version: eip-5.3.0. Branch `IKASAN-2852-console-bulk-flow-actions`, cut from `origin/5.1.x`
(71e0d16e8).

## Goal

On the **Modules** page, write-level users can tick several flows, or all of them, then:
- change their state together: Start, Start paused, Pause, Resume, Stop;
- change their startup type together: Manual, Automatic or Disabled. Disabled needs a comment.

## What is there today

- `webconsole/jar/.../assets/js/pages/modules.js` `moduleView()` draws the flows table with `table()` from `dom.js`.
  Each row has its own buttons (`flowActions()`), chosen by the flow's state (`actionsFor()`).
- `actions.js` `act()` runs one change, disables the page's buttons while it runs, then reloads and shows one message.
  On an error it shows the error and does not reload.
- REST (`rest-module` `ModuleControlApplication`):
  - `PUT rest/moduleControl` `{moduleName, flowName, action}`: one flow; action start, startPause, pause, resume, stop.
  - `PUT rest/moduleControl/startupMode` `{moduleName, flowName, startupType, comment}`: one flow. Refuses Disabled
    without a comment (400). Publishes the module to the dashboard after each call.
  - `PUT rest/moduleControl/startupMode/allFlows`: every flow of the module, not a chosen set.
- There is no checkbox or selection pattern in the console yet.
- Browser tests: `webconsole/ui-tests` `ModulesPageTest`. `ConsoleTestModule` has 3 flows (Scheduled Flow,
  Order Flow, Resubmission Flow), so a group of flows can be tested.

## Decisions to make

| | Question | Options | Recommended |
|---|---|---|---|
| D1 | How the console applies a group action | **A.** The browser calls the existing one-flow endpoints once per selected flow. **B.** Add a new REST endpoint that takes a list of flows. | **A.** No REST or server change, nothing new for the Dashboard to support, and each flow is changed and audited exactly as it is today. With dozens of flows it is still only dozens of small requests. B can follow if there are modules with hundreds of flows. |
| D2 | Order of the calls | One at a time, or several at once | **One at a time**, in the order of the table. The result is predictable, and the module is not asked to start many flows at the same moment. |
| D3 | Flows whose state does not allow the action (for example Start on a running flow) | Send it anyway and report the REST error, or skip it | **Skip it**, using the same rules as the row buttons (`actionsFor()`), and say so in the result message. |
| D4 | Comment for a group startup type change | Required only for Disabled; for Manual or Automatic, a blank comment clears each flow's old comment, as the single-flow form does | **As the single-flow form**: the comment entered is saved on every flow. The field says so. |
| D5 | Where the controls go | A toolbar above the flows table, or a dialog | **A toolbar** above the table that appears once a flow is ticked. It shows the count, the state buttons, and a startup type control. No dialog needed. |
| D6 | Confirmation | Which group actions ask first | **Decided:** only **Disabled** asks to confirm ("Disable 5 flows?"). State changes, Stop included, do not, like the row buttons. |

## Proposed design (with the recommended answers)

### The flows table (write-level users only)

- A first column with a checkbox per flow, labelled with the flow name for screen readers.
- A "select all" checkbox in the column heading. It is ticked when all flows are ticked, and shows as partly ticked
  (`indeterminate`) when some are.
- Read-level users see the table as today, with no checkboxes.

### The group toolbar

Shown above the table while at least one flow is ticked; hidden when none are.

```
[ 3 of 12 flows selected ]  [Start] [Start paused] [Pause] [Resume] [Stop]   Startup type [Manual v] Comment [______] [Set startup type]
```

- **State buttons** are always all shown. Each acts on the ticked flows whose state allows it. A button is disabled
  when no ticked flow allows it, and its tooltip says how many flows it will act on, for example "Starts 2 of the
  3 selected flows".
- **Startup type**: a select (Manual, Automatic, Disabled), a comment field and a **Set startup type** button.
  - The comment is required when Disabled is chosen: the field is marked required, the button is disabled while it is
    blank, and a message says why. The REST API refuses it too.
  - It acts on every ticked flow.

### Running a group action

A new helper `actMany()` in `actions.js`, next to `act()`:
- marks the page busy and disables its buttons, as `act()` does;
- sends one request per flow, one at a time, and keeps going when one fails;
- then reloads with one message, for example:
  - "Started 3 flows." or "Startup type set to Disabled on 4 flows.";
  - "Started 2 flows. Skipped 1 (already running): Order Flow.";
  - "Stopped 1 flow. 1 failed: Order Flow (the module's error message)."
- If every flow failed, it does not reload; it shows the errors, as `act()` does for one flow.
- The message is shown with the existing kept-message banner (`reloadWithMessage`).

### Files

| File | Change |
|---|---|
| `webconsole/jar/.../js/pages/modules.js` | Checkbox column and select-all in `moduleView()`; new `groupToolbar()`; the state rules reused from `actionsFor()`. |
| `webconsole/jar/.../js/actions.js` | New `actMany()`. `act()` is unchanged. |
| `webconsole/jar/.../js/dom.js` | `table()` allows a heading that is an element (for the select-all checkbox) and a class on rows, if it does not already. |
| `webconsole/jar/.../css/console.css` | Toolbar layout, narrow checkbox column. No inline styles or scripts (Content Security Policy). |
| `webconsole/ui-tests/.../ModulesPageTest.java` | New tests (below). |
| `webconsole/docs/console-guide.md` | Modules page: "Acting on several flows". New screenshot if the guide's images are regenerated. |
| `rest/rest-module` | None (D1 A). |

### Tests (`ModulesPageTest`, Playwright)

1. A read-level user sees no checkboxes and no toolbar.
2. A write-level user ticks two flows: the toolbar shows "2 of 3 flows selected"; select-all is partly ticked; ticking
   select-all ticks all three; unticking it clears them and hides the toolbar.
3. Group Start on two stopped flows starts both; then group Stop stops both, without asking first.
4. Mixed states: with one flow running and one stopped, group Start starts the stopped one and the message reports the
   running one as skipped.
5. Group startup type: set Automatic on two flows; both show `automatic` after the reload.
6. Disabled without a comment cannot be sent; with a comment, both flows show `disabled` and the comment is on each
   flow's page.
7. Cancelling the Disabled confirmation changes nothing.

Run them with the commands in AGENTS.md (`-Pci,webconsole-ui-tests -pl webconsole/ui-tests`), with
`-Dmaven.repo.local=$HOME/.m2/repository`.

## Out of scope (possible follow-ups)

- A REST endpoint for group actions (D1 B), if very large modules need it.
- A filter box to narrow the flows table by name or state before selecting.
- Group actions on the Dashboard.
