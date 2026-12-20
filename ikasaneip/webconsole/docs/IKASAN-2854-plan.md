# IKASAN-2854: console layout improvements (plan)

Status: **proposed, no code written yet**. Fix version: eip-5.2.1.
Branch `IKASAN-2854-console-layout-improvements`, cut from `5.2.x` (cd6b22eaa, which has IKASAN-2852).

Three changes. Changes 2 and 3 are layout only. Change 1 also renames the page's address. No REST endpoint changes,
and every control does what it did before.

## 1. Name the landing page "Flows"

**Today:** the page the console opens on is called **Modules** in four places: the top menu, the page heading, the browser
tab title, and the first breadcrumb on a flow's page and a component's page. Yet it lists the module's flows.

**Proposed:** use **Flows** in all four places, and move the page from `/modules` to **`/flows`**, as decided.

- The name comes from one place, `ConsolePage.PAGES`, which becomes `new ConsolePage("flows", "Flows", "read")`. The
  menu, the heading and the tab title all read it.
- The page's script is chosen by the page's id, so `pages/modules.js` becomes `pages/flows.js`.
- The breadcrumbs are set in that script, four times.
- `/flows?flow=…` and `/flows?flow=…&element=…` replace the `/modules` forms.
- The root `/`, the old JSP home `/home.htm`, and the page opened after logging in all go to `/flows`.
- **`/modules` stays as a redirect** to `/flows`, keeping the query string. Then bookmarks, links in emails or runbooks,
  and anything else that opens a module's console at `/modules` (for example the Dashboard, whose source is not in this
  repository) still land on the right flow or component. This is the same as what `/home.htm` already does.
- The page's **Module** card (name, description, version, activation) stays at the top of the page, unchanged. It is
  the only place that shows the module's details.

| | Question | Decision |
|---|---|---|
| D1 | Rename the address too (`/modules` → `/flows`)? | **Yes** (your call). `/modules` redirects to `/flows`, query string included, so old links keep working. |

This is not frontend only. Two small Java changes outside the scripts are needed; neither touches a REST endpoint:
- `webconsole/jar`, `ConsolePage` and `ConsoleConfiguration`: the page id, and the redirect from `/modules`.
- `rest/rest-module`, `WebSecurityConfig`: it has its own copy of the page list (`CONSOLE_PAGES`) and of the page that
  opens after login (`CONSOLE_HOME = "/modules"`). Both get `/flows`, and `/modules` is let through like `/home.htm`,
  so that it can redirect. The browser tests check that every page in the console's list passes the security chain,
  so a mismatch would fail them.

## 2. Show the wiretap triggers first on a component's page

**Today**, in this order:
1. the component's details;
2. Invoker configuration, folded;
3. Component configuration, open and often long;
4. Wiretap triggers, below all of that.

**Proposed**: the same sections in this order:
1. the component's details;
2. **Wiretap triggers**;
3. Invoker configuration;
4. Component configuration.

This is a one-line change to the order in `elementView()`.

| | Question | Recommended |
|---|---|---|
| D2 | Where exactly? | **Right after the component's details**, as the request asks: "before invoker configuration". Putting it above the component's details would push the component's name and position in the flow off the top. |

## 3. A flow's name, state, time in that state and buttons on one line

**Today** the Flow card takes three lines:
1. the card header: the flow's name, with the state badge at the far right;
2. "In this state since 2026-12-20 14:20:18.";
3. the buttons: Start, Pause, Stop and so on.

**Proposed** (see the mockups): one header line holds the name, the state badge, "since 2026-12-20 14:20:18" in
grey, and the state buttons on the right.
- On a narrow screen the line wraps, and the buttons go below.
- The flow's description, when it has one, stays under the line, as today. A flow with no description has no card body.

| | Question | Recommended |
|---|---|---|
| D3 | Where do the buttons go? | **On the right of the line**, where the state badge is today, as on the flows list, where the buttons are in the last column. |
| D4 | Read-level users have no buttons. Today they see "Starts when a user starts it." in their place. | **Leave it out.** The **Startup type** section right below already shows the startup type. The mockup shows it on the right, to compare. |

How it is built:
- `card()` in `dom.js` gets an optional `headerContent`, holding the elements to show after the title.
- `flowView()` passes the badge, the time and the buttons in it.
- New CSS keeps the header on one line, lets it wrap, and gives it the same height whether or not there are buttons.
- The `state-since` element and its `datetime` attribute stay, so other code and tests can still read the time.

## Files

| File | Change |
|---|---|
| `webconsole/jar/.../ConsolePage.java` | The page becomes `("flows", "Flows")`. `PATHS` lists `flows`. |
| `webconsole/jar/.../ConsoleConfiguration.java` | A redirect from `/modules` to `/flows` that keeps the query string. The root and `/home.htm` follow `ConsolePage.HOME`, so they need no change. |
| `rest/rest-module/.../WebSecurityConfig.java` | `CONSOLE_PAGES` and `CONSOLE_HOME` use `/flows`, and `/modules` is let through for its redirect. |
| `webconsole/jar/.../js/pages/modules.js` → `flows.js` | Renamed with `git mv`. The breadcrumbs say "Flows". `flowView()` builds the one-line header. `elementView()` puts the triggers first. |
| `webconsole/jar/.../js/pages/errors.js`, `exclusions.js` | Their links to a flow or component use `flows?…`. |
| `webconsole/jar/.../js/dom.js` | `card()` gets the header content option. |
| `webconsole/jar/.../css/console.css` | The one-line header. |
| `webconsole/jar/.../ConsoleControllerTest.java` | `/flows` in place of `/modules`, the script name, and the new redirect. |
| `rest/rest-module/...` security tests | The same, if any name the page list. |
| `webconsole/ui-tests/.../ConsoleShellTest.java` | The menu and heading are named "Flows", the addresses checked, and a new test for `/modules?flow=…` redirecting. |
| `webconsole/ui-tests/.../ModulesPageTest.java` → `FlowsPageTest.java` | Renamed. It covers the address, the breadcrumb text, the one-line flow header and the order of sections on a component's page. |
| `ErrorsPageTest`, `SystemEventsPageTest` | Their links and addresses become `flows?…`. |
| `webconsole/docs/console-guide.md` | "Modules page" becomes "Flows page" (with its anchor and the links to it), the address table lists `/flows` and the `/modules` redirect, and the flow and component sections describe the new layout. |
| `webconsole/docs/images/console-modules.png`, `console-flow.png`, `console-component.png` | Taken again. |

`ConsoleControllerTest` checks that the page paths match `ConsolePage.PAGES`, so it is updated with them.

## Tests

- **Changed:** the existing checks of "Modules" in the menu, heading and breadcrumbs now check for "Flows".
- **Changed:** the existing checks of `/modules` addresses, including where login and `/` lead, now check for `/flows`.
- **New:** `/modules` and `/modules?flow=X&element=Y` redirect to the same `/flows` address, both when logged in and
  through the login page.
- **Changed:** the check of the "In this state since" line now finds the time in the flow's header.
- **New:** on a flow's page, the name, the state, the time and the buttons are in the header.
  - A write-level user sees the buttons there.
  - A read-level user sees no buttons and no startup text.
- **New:** on a component's page, the sections come in the order Component, Wiretap triggers, Invoker configuration,
  Component configuration.
- Then the whole console browser suite is run.

## Validation done before any change

- I made the mockups by changing the live page in the browser after it loaded, with the test console module:
  - the landing page, before and after;
  - a running flow, before and after, for a write-level user, a read-level user and a phone;
  - a component, before and after.

  So they show the real styles and data. No source file was changed.
- I checked every place that names the page or depends on the changed text. They are the files listed above.
- I listed every use of the `/modules` address in the console, the security configuration, the tests and the guide.
  All of them are covered in the files table. Nothing else in this repository links to it.
