# IKASAN-2853: resubmit or ignore several exclusions together in the web console (plan)

Status: **implemented** with the recommended decisions D1 to D9. Fix version: eip-5.3.0.
Branch `IKASAN-2853-console-bulk-exclusion-actions`, cut from `IKASAN-2852-console-bulk-flow-actions` (0f7fe5a68),
because it reuses that branch's changes to `actions.js` (see D1). It is rebased with IKASAN-2852 when the 5.3 branch
is cut.

## Goal

On the **Exclusions** tab of the Exclusions page, write-level users can tick several exclusions, or all of them, then
**Resubmit** or **Ignore** them together:
- always **oldest first**, by the time each was excluded, one at a time;
- when one fails, the console asks whether to **skip** it and go on, or **stop**;
- one message at the end says what was done.

## What is there today

- `webconsole/jar/.../js/pages/exclusions.js`:
  - `exclusionsSearchView()` draws the search results: a paged table, **newest first** (`orderBy=timestamp`,
    `orderAscending=false`), 20, 50 or 100 a page (`PAGE_SIZES`).
  - Resubmit and Ignore exist only on one exclusion's own view (`decision()`). Each asks with `window.confirm`, sends
    `PUT rest/resubmission {moduleName, flowName, errorUri, action}`, then opens the Actioned view of that exclusion.
  - A harvested exclusion cannot be actioned in the console; the Dashboard must do it.
- REST `ResubmissionApplication`: one exclusion per call, synchronous. Any failure returns 404 with
  "An error has occurred when trying to resubmit or ignore the event. ..." (for example when the flow is stopped).
  Each call records the hospital action and a system event under the user.
- IKASAN-2852 (on the base branch) added `markBusy()` and `actMany()` to `actions.js`, and the checkbox and
  "select all" pattern on the Modules page.
- Browser tests: `ExclusionsPageTest`. `ConsoleTestModule.exclude(flow, uri, eventId, payload, harvested)` creates
  exclusions. Resubmitting one on **Scheduled Flow** (stopped) fails with "cannot be resubmitted when the flow ...";
  on **Resubmission Flow** (running) it succeeds and is recorded by `RecordingResubmissionService`, which keeps the
  order the events arrive in. So both the order and a failure can be tested.

## Decisions to make

| | Question | Options | Recommended |
|---|---|---|---|
| D1 | Base branch | 5.1.x, or on top of IKASAN-2852 | **On top of IKASAN-2852**, which is not merged yet. Both change `actions.js`; building on it avoids a conflict and reuses `actMany()`. The cost is that this PR waits for IKASAN-2852. |
| D2 | How the group action runs | **A.** The browser calls `PUT rest/resubmission` once per exclusion. **B.** A new REST endpoint that takes a list. | **A.** No server or Dashboard change. It is also the only way to ask the user after each failure, which a single bulk call cannot do. |
| D3 | Order | As shown, or oldest first | **Oldest first, always**: the selected exclusions are sorted by their exclusion time, ascending, before sending. Two with the same time keep the order the module returned them in, reversed (oldest first). Each request waits for the previous one to finish. |
| D4 | What can be selected | The current page, or every exclusion matching the search | **The current page.** A user who needs more can show 100 a page, or work page by page; because each page is newest first, the oldest exclusions are on the last page. "Select all N matching the search" is a possible follow-up. |
| D5 | The question after a failure | `window.confirm` (OK / Cancel), or a `<dialog>` with named buttons | **A `<dialog>`** with three buttons: **Skip and continue**, **Retry**, **Stop**. OK/Cancel is too easy to misread for this. The dialog names the exclusion (event id, flow, when it was excluded), gives the error, and says how many are left. Escape means Stop. |
| D6 | Ignore failures | Same as resubmit, or no question | **Same dialog.** Ignore fails rarely, but when it does the user should still choose. |
| D7 | Asking first | Ask once before starting, or not | **Ask once**, as one exclusion does today: "Resubmit 5 events, oldest first? Each is sent back into its flow." / "Ignore 5 events? They are dropped and not processed." |
| D8 | Harvested exclusions | Selectable and skipped, or not selectable | **Not selectable**: their checkbox is shown disabled, with a tooltip saying the Dashboard must action them. "Select all" leaves them out. |
| D9 | After the run | Reload the search, or open the Actioned tab | **Reload the search** with one message. Actioned exclusions disappear from the list, so what is left is what still needs doing. The message links to nothing; the Actioned tab lists everything done. |

## Proposed design (with the recommended answers)

### The results table (write-level users only)

- A first column with a checkbox per exclusion, labelled for screen readers with its event id and time, and a
  "select all" box in the heading, partly ticked when only some are ticked. As on the Modules page.
- Harvested exclusions: the checkbox is disabled, with a tooltip.
- Read-level users see the table as today.

### The group bar

Shown above the results while at least one exclusion is ticked:

```
[ 4 of 20 exclusions selected — processed oldest first ]   [Resubmit] [Ignore]
```

### Running a group action

A new helper in `actions.js`, extending what `actMany()` does:

```
actInOrder(items, operation, { describe, onFailure })
```

- It sends one request at a time, in the order given; the page sorts the items oldest first before calling it.
- When a request fails, it calls `onFailure(item, error, remaining)` and waits for the answer:
  - `skip`: note it as skipped with the reason, then go on;
  - `retry`: send the same request again;
  - `stop`: leave this one and all that follow.
- At the end it reloads the page with one message, for example:
  - "Resubmitted 4 events, oldest first.";
  - "Resubmitted 3 events. Skipped 1: event 123 (the flow is stopped).";
  - "Resubmitted 2 events. Stopped at event 456 (the error); 3 were left as they were."
- The reasons go to the error banner, as in IKASAN-2852. If nothing succeeded and the user stopped, the page does not
  reload; it shows the error.
- `actMany()` becomes a thin wrapper over it (no question: failures are recorded and the run goes on), so the
  Modules page behaves exactly as before.

The question is a new `askAfterFailure()` in `dom.js` (or a small `dialog.js`): a native `<dialog>` built with `h()`,
opened with `showModal()`, resolving to `skip`, `retry` or `stop`. No inline script or style, so the Content Security
Policy is unchanged.

### Files

| File | Change |
|---|---|
| `webconsole/jar/.../js/pages/exclusions.js` | Checkbox column, "select all" and the group bar in `exclusionsSearchView()`; sorting oldest first; the start question; the failure question. |
| `webconsole/jar/.../js/actions.js` | New `actInOrder()`; `actMany()` built on it. |
| `webconsole/jar/.../js/dom.js` (or new `dialog.js`) | `askAfterFailure()`, the `<dialog>`. |
| `webconsole/jar/.../css/console.css` | Dialog and bar styles. |
| `webconsole/ui-tests/.../ExclusionsPageTest.java` | New tests (below). |
| `webconsole/docs/console-guide.md` | Exclusions: "Resubmitting or ignoring several exclusions". |
| `rest/rest-module` | None (D2 A). |

### Tests (`ExclusionsPageTest`, Playwright)

1. A read-level user sees no checkboxes and no group bar.
2. A harvested exclusion's checkbox is disabled, and "select all" leaves it out.
3. Resubmit three exclusions on Resubmission Flow, excluded in a known order but shown newest first: after the run,
   `RecordingResubmissionService` received them **oldest first**, all three are on the Actioned tab under the user,
   and the message counts three.
4. Ignore two exclusions: both are on the Actioned tab as Ignored.
5. A failure, then **Skip**: select one exclusion on the stopped Scheduled Flow between two on Resubmission Flow; the
   dialog names the failing one; after Skip the other two are resubmitted and the message names the skipped one.
6. A failure, then **Stop**: the same set; after Stop, the exclusions after the failing one are still in the list.
7. Cancelling the start question changes nothing.
8. The existing Modules page tests still pass (`actMany()` is now built on the new helper).

## Out of scope (possible follow-ups)

- Selecting every exclusion that matches the search, across pages (D4).
- A REST endpoint for group resubmission (D2 B).
- Group actions on the Actioned tab.
