# IKASAN-2843: Errors and exclusions in the console

Status: **done** (phases 1 to 6). Follows [IKASAN-2840](IKASAN-2840-plan.md), which replaced the JSP console with a REST-only console.
Decisions D1–D6 are accepted.

## Goal

Small, incremental additions to the new console. This first one lets users:
- search the module's **errors** and see one error in full;
- search the module's **exclusions**, see one exclusion with its error, and **resubmit** or **ignore** it;
- see what was done to exclusions that were resubmitted or ignored, by whom and when;
- see whether an error or exclusion has been **harvested** (copied to the Dashboard).

## Fixed decisions (carried over from IKASAN-2840)

| | Decision |
|---|---|
| Architecture | The console is a browser client of `/rest/**`. Pages are a server-rendered shell; all data and actions go through REST. |
| JavaScript | Plain ES modules, no third-party JavaScript, no inline scripts or styles (CSP). Bootstrap 5.3 for styling only. |
| REST compatibility | The Dashboard keeps working. REST changes are additive; existing paths, payloads and status codes keep their meaning. |
| Security levels | Searches and views are read level (`@IkasanRead`); resubmit and ignore are write level (`@IkasanWrite`). |
| Changes | A change is sent to REST; on success the page reloads and reads again from REST (`actions.js`); on failure the input stays and the error is shown. Destructive actions ask first. |
| Searches | The search is kept in the address bar (`search.js`), newest first, 20, 50 or 100 a page, from a `PagedSearchResult`. |
| Commits | One commit per phase, prefixed `IKASAN-2843`. Each phase leaves the build green and the browser tests passing. |

## What exists today

| Need | Today | Gap |
|---|---|---|
| Error search | `GET /rest/error/` (read): flow, component, from/until, paging, order | No tests (`ErrorApplicationTest` does not exist). |
| One error | `ErrorReportingService.find(uri)` | **No REST endpoint.** |
| Exclusion search | `GET /rest/exclusion/` (read): flow, component, identifier, from/until, paging, order | No tests (`ExclusionApplicationTest` does not exist). |
| One exclusion | `ExclusionManagementService.find(errorUri)` | **No REST endpoint.** |
| Resubmit / ignore | `PUT /rest/resubmission` (write), body `ResubmissionRequestDto` with `action` = `resubmit` or `ignore` | See "Resubmission today" below. |
| Actioned exclusions | `HospitalManagementService.getExclusionEventActionByErrorUri`, `getActionedExclusions` (a size limit, no paging, no ordering choice) | **No REST endpoint**, and no paged search to build one on. |
| Harvested flag | `ExclusionEventImpl` and `ErrorOccurrenceImpl` have `isHarvested()` and `getHarvestedDateTime()` with no Jackson annotations | Very likely already in the JSON as `harvested` and `harvestedDateTime`, but no test pins it. |

### How errors, exclusions and actions relate

- An error (`ErrorOccurrence`) has a `uri`. When the error's action is to exclude, an exclusion (`ExclusionEvent`) is
  stored with `errorUri` = that `uri`. That is the only link between them.
- **Resubmit and ignore both delete the exclusion** (`HospitalServiceImpl`) and store an `ExclusionEventAction`
  (`RESUBMIT` or `IGNORED`, who, when, the event). So an exclusion is actioned once: after that it is no longer an
  exclusion and cannot be resubmitted or ignored again. If a resubmitted event fails again, the flow creates a **new**
  error and, if excluded again, a **new** exclusion with a new `errorUri`, which can then be resubmitted or ignored.
- Exclusions are never housekept in the module (`HibernateExclusionEventDao.deleteAllExpired` is unsupported): they
  stay until they are actioned. Errors are housekept after their time to live, and can be deleted as soon as they are
  harvested (`deleteOnceHarvested`). So **an exclusion's error may be gone** while the exclusion is still there.

### Harvesting

- The Dashboard's harvesting job copies errors and exclusions out of the module and marks them `harvested = true`
  with a `harvestedDateTime`. The module's REST search returns the entity classes as they are, so the flag should
  already be in the response; phase 1 adds a test to pin it rather than adding a field.
- `ExclusionEventAction` has **no** harvested flag and is not harvested. If a harvested exclusion were resubmitted or
  ignored in the module, the Dashboard would keep its copy and not be told. That is why the console does not act on
  harvested exclusions (D4): they are actioned from the Dashboard.
- Consequence: in a module that a Dashboard harvests, most exclusions are harvested within one harvesting cycle,
  so the console's Resubmit and Ignore are mainly useful for modules without a Dashboard, or before harvesting runs.

### Resubmission today

- `userName` from the body is written to the **system event**, while the hospital action records the **logged-in**
  user (`UserUtil.getUser()`). The Dashboard talks to the module through a service account (HTTP Basic), so it
  must send `userName` for the Dashboard user it acts for; today that name reaches the system event but not the
  hospital action. A console user, on the other hand, could put someone else's name in the audit trail. Fixed in
  phase 3 (D2).
- Kept as they are (D5): `moduleName` from the body, every failure answering `404`, and malformed requests caught
  by the catch-all.

## Phases

### Phase 1: REST for errors and exclusions (no UI)
- Tests for the existing searches: `ErrorApplicationTest`, `ExclusionApplicationTest` (MockMvc, as the other
  `*ApplicationTest` classes), each with the allowed and refused case per level (`AuthorisationAssertions`), the date
  format `400`, and the `harvested` / `harvestedDateTime` fields in the JSON.
- `GET /rest/error/{uri}` (read): one error, or `404` when it does not exist or belongs to another module.
- `GET /rest/exclusion/{errorUri}` (read): one exclusion, or `404` as above.
- URIs contain `:` and `/` characters: check first whether a path variable survives Spring's path matching; if not,
  the endpoints take the URI as a query parameter. Pick one form and use it for every endpoint in this ticket.
- Add the new endpoints to `RestEndpointLevelsTest` and to `rest/rest-module/readme.md`.
- Done when: each endpoint has tests for found, not found, other module, and each level.
- Done: `GET /rest/error/{uri}` and `GET /rest/exclusion/{errorUri}` (read level), 404 with a message when there is no
  such error or exclusion in this module. Path variables are used: error URIs are the error's hash code as text
  (digits and a leading `-`), which a path variable carries unchanged. `ErrorApplicationTest` and
  `ExclusionApplicationTest` (9 tests each) cover the searches (filters passed through, this module only, bad date
  `400`, harvested fields) and the single lookups (found, not found, other module), and refuse a user without a
  console authority. They use the real `ErrorOccurrenceImpl` and `ExclusionEventImpl` (test-scope dependencies on
  `ikasan-error-reporting-service` and `ikasan-exclusion-service`), so they check the JSON the endpoints really return.
- Checked: `harvested` and `harvestedDateTime` were already in the search JSON; no field was added.
- Readme: new "Error Service" and "Exclusion Service" sections (the searches were not documented before).

### Phase 2: REST for actioned exclusions (no UI)
Needed before the Exclusions page (D3).
- Spec (additive): a paged search on `HospitalManagementService`, returning `PagedSearchResult<ExclusionEventAction>`,
  with the same parameters as the exclusion search: page, size, order by, ascending, module, flow, action
  (`resubmitted`/`ignored`), actioned by, from, until. Implemented in the hospital DAO with a criteria query and a
  count, as `HibernateExclusionEventDao` does for exclusions. The existing methods are unchanged.
- `GET /rest/exclusion/action/` (read): the paged search. `GET /rest/exclusion/action/{errorUri}` (read): one action,
  or `404`.
- The event bytes are left out of the search results (only the single action returns them), so a page of results
  stays small.
- DAO tests on H2 for the search and count; `ExclusionActionApplicationTest` (or new cases in
  `ExclusionApplicationTest`) for each endpoint and level; `RestEndpointLevelsTest`; readme.
- Done when: those tests pass.
- Done: a new spec interface, `ExclusionEventActionSearchService` (in `ikasan-spec-hospital`, which now depends on
  `ikasan-spec-search`), instead of a new method on `HospitalManagementService`: adding an abstract method to an
  existing spec interface would break other implementations of it (such as the Dashboard's), and a separate search
  interface is how exclusions do it (`ExclusionSearchService`). `HospitalDao.find` builds the query with criteria and
  counts the matches; it orders only by timestamp, module, flow, error uri, action or actioned by (anything else is an
  `IllegalArgumentException`, answered `400`), newest first by default, and by id after that so pages are stable.
  `ExclusionEventActionSearchServiceImpl` is a bean of `HospitalAutoConfiguration`; `ikasan-hospital` now depends on
  `ikasan-persistence` for `ArrayListPagedSearchResult`.
- Done: `ExclusionActionApplication` at `/rest/exclusion/action`: `GET /` (read) returns this module's actions as
  `ExclusionEventActionDto` (error uri, module, flow, action, actioned by, time; no event), `GET /{errorUri}` (read)
  returns one action with its event, or `404` when there is none for this module. The action filter takes the stored
  values, `re-submitted` and `ignored`.
- Tests: `HibernateHospitalDaoTest` 6 new (filters, time range, paging and count, ordering, unknown order),
  `ExclusionActionApplicationTest` 10, `RestEndpointLevelsTest` lists both endpoints. Readme: "Exclusion Action
  Service".
- Found: actions are housekept 30 days after they were taken (`HibernateHospitalDao.housekeep`), so the Actioned tab
  shows the last 30 days.
- Found, not fixed (pre-existing): the exclusion search filters `componentName` on a `flowElementName` property that
  `ExclusionEventImpl` does not have, so it cannot work. The exclusion record does not hold the component, but its
  linked error does (`errorUri` is the error's `uri`; the component is its `flowElementName`). The readme no longer
  lists `componentName` for exclusions and says to get the component through the linked error. Filtering exclusions
  by component is left to the Errors page: joining exclusions to errors in the database would couple two persistence
  units, and the error may already be housekept or deleted once harvested.

### Phase 3: Resubmission records the right user
- The user is resolved once and used for **both** the hospital action and the system event (D2):
  - a console call (session login) records the logged-in user; a `userName` in the body is ignored;
  - a service-account call (HTTP Basic, as the Dashboard makes) records the `userName` from the body when given, else
    the logged-in account.
- No status code, path or payload changes (D5).
- Tests in `ResubmissionApplicationTest`: session call with and without a `userName` in the body, Basic call with and
  without one, and that the hospital action and system event agree.
- Readme entry updated to say when `userName` is used.
- Done when: those tests pass and a Dashboard-style call behaves as before, except that its user now also reaches
  the hospital action.
- Done: `UserUtil.getUser(request, userName)` resolves the user once, and `ResubmissionApplication` passes it to both
  the hospital action and the system event. A request is a console call when its security context is held in the
  HTTP session: the form login stores it there, while HTTP Basic authenticates each request and stores nothing. So a
  Basic call that also carries a console session cookie counts as a console call, and a console user cannot pass as a
  service account by adding an `Authorization` header. A blank `userName` counts as none.
- Tests: `ResubmissionApplicationTest` 6 new (session with and without a `userName`, Basic with, without and with a
  blank one, for resubmit and ignore, each checking the hospital action and the system event).
  `RestEndpointSecurityTest` 2 new, through the real filter chain and login: a session call records the logged-in
  user, a Basic call records the `userName` from the body.
- Readme: the resubmission entry lists `userName` and says which user is recorded.
- Not changed: the other endpoints that take a user name (flow control, replay, wiretap, configuration) still record
  the name in the body for console calls too. They can move to `UserUtil.getUser(request, userName)` in a later change.

### Phase 4: Errors page
- `ConsolePage("errors", "Errors", "read")`, `PATHS`, `WebSecurityConfig.CONSOLE_PAGES`, `assets/js/pages/errors.js`.
- Search: flow (select from the module's flows), component, from, until. Results: time, flow, component, error
  message (shortened), exception class, action, harvested. Newest first, paged.
- One error (`?error=`): message, exception class, flow and component (linked to their pages in Modules), time,
  expiry, action, user action / actioned by when set, harvested and when, the stack trace (folded `<details>`), the
  event as string (reusing `payload.js` for indenting JSON and XML). If an exclusion with this URI exists, a link to it.
- The browser test module (`ConsoleTestModule`) seeds errors through `ErrorReportingService`, some harvested.
- Browser tests (`ErrorsPageTest`): search by each field, paging, detail, the link to the exclusion, no console
  errors or CSP violations, and the page per role.
- Done when: those tests pass and the page matches the other search pages in look and behaviour.
- Done: `ConsolePage("errors", "Errors", "read")` after Wiretap events in the navigation, `PATHS`,
  `WebSecurityConfig.CONSOLE_PAGES`, and `assets/js/pages/errors.js`, built like the Wiretap events page. Results:
  time (the link to the error), flow, component, error message (shortened to 120 characters, the full message in its
  tooltip), exception (simple name, the full name in its tooltip), action, harvested.
- One error: message, exception, flow and component (linked to the Modules page), time, expiry, action, event id,
  related event id, user action / actioned by / when when set, harvested and when, the stack trace folded away, and
  the event (`payload.js`), or "No event was recorded with this error."
- Exclusion: only for an error whose action is `ExcludeEvent`. The page asks for the exclusion first
  (`GET rest/exclusion/{uri}`): when held, it says the event waits to be resubmitted or ignored, with its event id and
  harvested state. Otherwise it asks for the action (`GET rest/exclusion/action/{uri}`) and says who resubmitted or
  ignored it and when, or that the module no longer holds either. It is not yet a link: the Exclusions page arrives
  in phase 5, which turns it into one. The browser logs the `404` of a lookup that finds nothing; that is expected.
- Found: the error search leaves out errors with a `userAction` (`HibernateErrorReportingServiceDao.getCriteria`),
  so errors a user has actioned are not listed. "GET Error" still returns them. The readme says so.
- Browser test module: `ConsoleTestModule.reportError`, `exclude` and `actionExclusion` store errors, exclusions and
  exclusion actions directly through their DAOs (phase 5 reuses them). Each test reports its errors against its own
  component name and searches by it, because the module is shared.
- Tests: `ErrorsPageTest` 13 (search by component, flow and time, paging, search kept on return, harvested in the
  results and the error, links to the Modules page, the three exclusion states, no event, markup shown as text,
  shortened messages, unknown error). `ConsoleShellTest`, `ModulesPageTest`, `ConsoleControllerTest` and
  `WebSecurityConfigTest` list the new page. All 66 browser tests pass; REST module 326, console jar 15.

### Phase 5: Exclusions page: Exclusions and Actioned tabs, resubmit and ignore
- `ConsolePage("exclusions", "Exclusions", "read")`, as in phase 4, `assets/js/pages/exclusions.js`. The tab is kept
  in the address bar (`?tab=actioned`) like the rest of the search.
- **Exclusions tab.** Search: flow, identifier (event id), from, until. Results: time, flow, component and error
  message (both from the linked error), identifier, harvested. When the linked error is no longer held, the row says
  so instead of leaving component and message blank.
- **Linked errors in one call per page.** A new read endpoint, `GET /rest/error/uris?uri=..&uri=..`, returns this
  module's errors for the given uris through the existing `ErrorReportingService.find(List<String> uris)`, at most
  one page's worth (the request is refused above 100 uris). Uris with no error are left out, so the page can tell which
  errors are gone. Tests: found, some missing, other module's errors left out, too many uris, each level; listed in
  `RestEndpointLevelsTest` and the readme.
- To find exclusions by component, the user searches the Errors page by component and follows an error's link to its
  exclusion (phase 4). The Exclusions tab has no component filter.
- One exclusion (`?exclusion=`): its fields, the linked error with its component and message, linked to the Errors
  page (or "error no longer held by the module"), harvested and when.
- Write-level users see **Resubmit** and **Ignore** on an exclusion that is **not harvested**. Each asks first, in a
  `<dialog>`, saying what will happen (resubmit: the event is sent back into the flow; ignore: the event is dropped;
  both: the exclusion moves to the Actioned tab).
- A **harvested** exclusion shows no buttons, only a note that it has been harvested to the Dashboard and is
  actioned there (D4).
- After success the exclusion no longer exists, so instead of reloading the same page the console opens its action
  (`?action=`): resubmitted or ignored, by whom, when. A refused or failed action keeps the page and shows the error.
- **Actioned tab.** Search: flow, action, actioned by, from, until. Results: when, flow, action, actioned by. Only the
  last 30 days are held.
  One action (`?action=`) shows its fields.
- The browser test module gets a flow whose consumer implements `ResubmissionService`, and seeds exclusions through
  `ExclusionManagementService` with serialised events from that flow, one of them harvested, and some actions.
- Browser tests (`ExclusionsPageTest`): search on both tabs, detail, link to and from the error, resubmit and ignore
  for a write user (the exclusion moves to Actioned with the logged-in user, a system event is written), no buttons on
  a harvested exclusion, no buttons and a refused call for a read user, the confirmation can be cancelled, CSRF.
- Done when: those tests pass.
- Done: `ConsolePage("exclusions", "Exclusions", "read")` after Errors, `assets/js/pages/exclusions.js`. The two tabs
  are links (`?tab=actioned` for Actioned), so each tab's search is kept in the address bar like the other pages.
- Done: `GET /rest/error/uris?uri=..` (read) returns `ErrorSummaryDto` (uri, module, flow, component, message,
  exception, action, time; no stack trace or event), in the order asked, this module's only; more than 100 uris is
  `400`. The Exclusions tab fetches the errors of a page in one request and says "The module no longer holds the
  error." when one is gone. `ErrorApplicationTest` 5 new, `RestEndpointLevelsTest`, readme "GET Errors by uri".
- Done: one exclusion shows its flow, event id, time and harvested state; its error's component, message, exception
  and time, with a link to the Errors page; and **Resubmit** and **Ignore** for a write-level user. Each asks first and
  calls `PUT /rest/resubmission`; on success the console opens what was done, on the Actioned tab, with "The event was
  resubmitted." or "The event was ignored."; a refused call keeps the page and shows why. A harvested exclusion shows
  a note to action it from the Dashboard instead (D4); a read-level user sees that the write level is needed.
- Done: an exclusion that is no longer held says so, or, when it was actioned, who did what and when, with a link to
  the action. The Errors page now links to the exclusion and to the action.
- Changed from the plan:
  - The question before Resubmit and Ignore is `window.confirm`, not a `<dialog>`: the rest of the console asks that
    way (module activation, scheduler standby, trigger and configuration deletes).
  - One action is opened with `?tab=actioned&exclusion={errorUri}`, not `?action=`: `action` is the Actioned tab's
    search filter, and the two clashed. The same parameter opens an exclusion and, on the Actioned tab, what was done
    with it.
  - The exclusion's own event is not shown: it is stored serialised, so it is not readable. The page links to the
    error, which shows the event as text.
- Fixed (pre-existing): `HibernateErrorReportingServiceDao.find(List<String> uris)` read its results as a stream.
  Outside a transaction, as the REST API reads, the connection was closed before the stream was read, so the lookup
  failed with "LogicalConnectionManagedImpl is closed". It now reads a list. `HibernateErrorReportingServiceDaoTest`
  has a test for the lookup; that test's set-up does not close the connection early, so the browser tests are the
  ones that would catch the failure again.
- Browser test module: a third flow, `Resubmission Flow`, started with the module. Its resubmission service records
  what it receives instead of sending it through the flow, so tests can see that the event really was resubmitted.
  Exclusions are stored with the payload serialised by the flow's serialiser, as the flow stores them. The other flows
  stay stopped, as the Modules tests expect; resubmitting to a stopped flow is refused, which one test relies on.
- Tests: `ExclusionsPageTest` 18 (a read user finds an exclusion and its error but cannot action it, error no longer
  held, paging, search by flow and time, resubmit and ignore with the logged-in user and the system event, cancelling
  the question, harvested, a refused resubmission, a read user refused by the API, a resubmission without the CSRF
  token refused, unknown and already actioned exclusions, the Actioned tab's search by action and user, by flow and
  time, its paging, one action and an unknown action, the links from the Errors page). All 84 browser tests pass;
  REST module 331, console jar 15, error reporting 22.

### Phase 6: Documentation
- `console-guide.md`: Errors and Exclusions sections (including why harvested exclusions cannot be actioned), with
  screenshots from the browser-test module.
- `UpgradePath.md`: the new REST endpoints and spec method, and the change in which user resubmission records.
- `rest-module/readme.md` checked against the code; `AGENTS.md` "Where to look" if needed.
- Done (guide): `console-guide.md` has two new sections, 7 "Errors" and 8 "Exclusions" (the later sections are
  renumbered). Errors covers the search, the error actions, one error with its stack trace, event and exclusion, and
  harvesting. Exclusions covers what resubmit and ignore do, both tabs, who can action an exclusion, why a harvested
  one cannot be actioned in the console, what resubmission needs from the flow, and which user is recorded. The
  addresses table, the write level and the introduction mention the new pages. Five screenshots in `images/`
  (`console-errors`, `console-error`, `console-exclusions`, `console-exclusion`, `console-actioned`) were taken from the
  browser-test module with Playwright at 1280x800, as for IKASAN-2840; the screenshot test was not committed.
- Done (upgrade notes): an "Errors and exclusions in the console (IKASAN-2843)" section at the top of the root
  `UpgradePath.md`: the new pages and levels, the harvested rule, which user resubmission records before and after,
  the new REST endpoints, the `componentName` exclusion filter that never worked, the new spec interface, the new
  `HospitalDao.find` method, the new dependencies and the DAO fix.
- Checked: `rest-module/readme.md` matches the endpoints' paths, parameters, defaults and status codes. `AGENTS.md`
  already points to the console guide and to the error-handling modules; no change.

## Decisions

| | Decision | Status |
|---|---|---|
| D1 | Two pages, **Errors** and **Exclusions**, linked to each other, rather than one combined page. They are searched by different fields, and only exclusions have actions. | decided |
| D2 | Console calls (session login) record the logged-in user. Service-account calls (HTTP Basic, the Dashboard) may send `userName` for the user they act for. Both the hospital action and the system event record the same user. | decided |
| D3 | The Exclusions page has an **Actioned** tab: what was resubmitted or ignored, by whom and when. The REST search for it is built first (phase 2). | decided |
| D4 | The console does not resubmit or ignore **harvested** exclusions: the buttons are not shown and a note says they are actioned from the Dashboard. The REST endpoint itself is unchanged, because the Dashboard uses it for exactly those exclusions. | decided |
| D5 | `PUT /rest/resubmission` keeps its status codes, `moduleName` handling and error answers as they are today. | decided |
| D6 | No bulk resubmit / ignore in this ticket. Can follow as a separate change using the same endpoint. | decided |

## Risks

- **Large payloads in search results.** Both existing searches return the event bytes for every row (exclusions as
  base64, errors also as a string). A page of 100 large events can be slow. Mitigation: page size defaults to 20; if
  needed, a later additive `?withEvent=false` parameter. The new actioned search leaves the bytes out from the start.
- **Exclusion event is serialised bytes.** It may not be readable text. The page shows the linked error's
  event-as-string, and the raw exclusion bytes only on request.
- **Resubmission needs a flow that supports it.** Flows whose consumer is not a `ResubmissionService` fail; the error
  from REST is shown as it is (`404` with a message, D5).
- **D4 is enforced in the console only.** A read-write console user could still call `PUT /rest/resubmission`
  directly for a harvested exclusion. Enforcing it in REST for session calls would need a new refusal answer, which
  D5 rules out for now.
