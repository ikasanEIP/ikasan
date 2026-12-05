# IKASAN-2840: Replace the JSP web console with a REST-only console

Status: **done** (phases 1 to 9). Branch `IKASAN-2840-webconsole-rest-migration`, cut from `origin/5.1.x`.
Decisions D1–D5 were accepted as recommended. User management is dropped from the new console (see below).

## Goal

Remove JSP, Spring Web Flow, JSTL, Jasper and the bundled jQuery / jQuery UI from Ikasan, because they carry CVEs
that cannot be patched. The replacement console is a browser client of the module's existing `/rest/**` API
(option A). The REST API becomes the only way into module data and control. The JSP-specific controllers are
decommissioned.

## Fixed decisions

| | Decision |
|---|---|
| Architecture | Option A: pages are rendered by the server as a shell only. All data and actions go through `/rest/**` from the browser. |
| Credentials | Nothing is stored. The console uses the form-login session (cookie only). HTTP Basic stays for machine clients such as the Dashboard. |
| JavaScript | No third-party JavaScript libraries. Plain ES modules served from `'self'`, so the current CSP `script-src 'self'` stays. Native `<input type="date">` and `<dialog>` replace jQuery UI. |
| REST compatibility | The Dashboard keeps working: existing REST paths, payloads and the `WebServiceAdmin` role keep their meaning. REST changes are additive. |
| Commits | One commit per phase, prefixed `IKASAN-2840`. Each phase leaves the build green and the module runnable. |

## What is being replaced (inventory on 5.1.x)

| Item | Where | Count |
|---|---|---|
| JSP pages | `webconsole/boot-war/src/main/resources/META-INF/resources/**` | 41 (8 unreferenced: admin `errors/*`, `exclusions/*`) |
| Web Flow definitions | `WEB-INF/configuration/*.xml`, `WEB-INF/triggers/trigger.xml` | 4 |
| Bundled JS/CSS | `js/jquery-1.4.2.min.js`, `js/jquery-ui-1.7.2.custom.min.js`, `js/ikasan.js`, `css/jquery/redmond/*` | 3 JS, 1 theme |
| JSP controllers | `webconsole/jar/.../controller/*` | 7 controllers, 36 mappings (`*.htm`) |
| Web Flow support | `TriggerDetailsService`, `ConfigurationManagementService`, `command/*`, `converter/*`, `SpringConversionService` | |
| Unused security classes | `web/security/*` (voter, after-invocation providers) | 4 |
| Dependencies | `spring-webflow`, `spring-js`, `spring-js-resources`, `spring-binding`, `spring-security-taglibs`, `jakarta.servlet.jsp.jstl(-api)`, `tomcat-embed-jasper`, `thymeleaf-spring5` (unused, wrong Spring line) | root pom, `ikasan-eip-standalone`, `ikasan-eip-standalone-bom`, webconsole poms |

The webconsole jar also carries infrastructure that the REST API and every module need, so it cannot simply be
deleted:
- `WebSecurityConfig`: the module's only security filter chain (form login, Basic, CSRF, CSP).
- `IkasanWebAutoConfiguration`: `userService`, `dashboardUserService`, `securityService`, the security DAOs,
  `passwordEncoder`, `ikasanAuthenticationProvider` and the security `entityManagerFactory`.
- `security-service-boot-conf.xml`: transaction advice for core services (hospital, wiretap, error reporting, triggers, startup control).
- Both configuration classes are imported by `builder/jar` `IkasanBaseAutoConfiguration`, so every integration module gets them.

## Console feature to REST mapping

| Console feature (today) | REST endpoint | Gap |
|---|---|---|
| Module and flow view, flow start/stop/pause/resume | `GET /rest/metadata/module/{m}`, `GET/PUT /rest/moduleControl/...` | none |
| Flow startup type and comment | `GET/PUT /rest/moduleControl/startupMode` | none |
| Module, flow, component and invoker configuration (view, edit, delete) | `GET/PUT/DELETE /rest/configuration/...` | none: `GET` returns the default configuration when none is stored and `PUT` stores it (`createConfiguration.jsp` case) |
| Wiretap triggers (create via Web Flow, delete) | `PUT /rest/wiretap/trigger`, `DELETE /rest/wiretap/trigger/{id}`, `GET /rest/wiretap/triggers` | none |
| Wiretap event search, paging, event detail, pretty payload | `GET /rest/wiretap/` (paging and filters), `GET /rest/wiretap/event/{identifier}` | added in phase 4; pretty-printing moves to the browser |
| Wiretap housekeeping button | | **decommissioned**: not ported; the scheduled housekeeper still runs |
| System event search | `GET /rest/systemEvent/` | none |
| System event housekeeping button | | **decommissioned**: not ported; the scheduled housekeeper still runs |
| Scheduler view, standby, resume | `GET /rest/scheduler/`, `GET /rest/scheduler/status`, `POST /rest/scheduler/standby`, `/resume` | `status` added in phase 6: the triggers do not say whether the scheduler is in standby |
| Users: list, view, create, delete, enable/disable, change password, grant/revoke authority | | **decommissioned**: no page in the new console and no new REST endpoint |
| Who am I (name, authorities, to show or hide actions) | `GET /rest/user/current` | added in phase 4 |

Removing the user pages does not remove the user store. Login still uses `UserService`, `SecurityService` and the
security tables, so those beans stay.

## Security model

Today all 55 REST rules are `hasAnyAuthority('ALL','WebServiceAdmin')`. Console users hold `ReadBlueConsole` or
`WriteBlueConsole`, so they would be refused. Today's URL rules also let a `ReadBlueConsole` user start and stop
flows (`/modules/**`); the new levels close that (D2).

| Level | Authorities | Covers |
|---|---|---|
| read | `ALL`, `WebServiceAdmin`, `ReadBlueConsole`, `WriteBlueConsole` | every `GET` used by the console |
| write | `ALL`, `WebServiceAdmin`, `WriteBlueConsole` | flow control, startup mode, configuration, triggers, scheduler, replay, resubmission |
| admin | `ALL`, `WebServiceAdmin` | every endpoint the console does not use: replay, resubmission, in-doubt transactions, logs, filters, persistence (their current rule) |

The levels become annotations (for example `@IkasanRead`, `@IkasanWrite`, `@IkasanAdmin`) so that the rules live in one place.

Filter chain target:
- One chain still serves `/rest/**`. It accepts a session (console) or HTTP Basic (machine clients).
- The console never triggers a Basic prompt: `/rest/**` answers `401` without `WWW-Authenticate` when the request is
  from the console (`X-Requested-With: XMLHttpRequest`, Spring Security's default). This stops browsers caching Basic
  credentials and sending them cross-site.
- CSRF is enforced on `/rest/**` for session-authenticated state changes. The token is kept in the session and the
  console page carries it (phase 5), sent back as the `X-CSRF-TOKEN` header. REST requests that carry an
  `Authorization` header are exempt, as Basic clients are today.
- REST POSTs with a content type an HTML form can send (`application/x-www-form-urlencoded`, `multipart/form-data`,
  `text/plain`) get `415`. A cross-site page can only send GET and POST without a CORS preflight, so PUT and DELETE need no check.
- Session cookie: `HttpOnly` (Boot default), `SameSite=Lax` (set by Ikasan unless the module sets
  `server.servlet.session.cookie.same-site`), `Secure` via `server.servlet.session.cookie.secure=true` when served over
  HTTPS. Session fixation protection and the idle timeout are Spring defaults.
- Basic requests do not create a session.
- `IkasanAuthentication` implements `CredentialsContainer`, so the password is erased after login and never sits in the session.
- `/modules/**` and `/j_spring_security_check` leave the CSRF ignore list. `ikasan.additional.unsecured.endpoint` keeps working.

## Phases

Each phase is one commit. Phases 1 to 4 change no UI. Old and new consoles run side by side in phases 5 and 6.

### Phase 1: Move shared infrastructure out of the webconsole jar (refactor only)
- Move `WebSecurityConfig`, the security beans from `IkasanWebAutoConfiguration` and `security-service-boot-conf.xml`
  into their new home (see D4), and keep class names where possible.
- `IkasanWebAutoConfiguration` keeps only the JSP view resolvers and controllers.
- Update the imports in `IkasanBaseAutoConfiguration`.
- Done when: the full CI build passes, and a sample module starts with the old console and REST behaving as before.

### Phase 2: Security hardening
- `IkasanAuthentication` implements `CredentialsContainer`, with a unit test.
- Filter chain as in the target: CSRF for session-authenticated `/rest/**`, no Basic challenge for console requests,
  cookie settings, content-type rule. Remove `/modules/**` from the CSRF ignore list and turn `deleteTrigger.htm` from GET into POST, so the old console keeps working.
- Security tests (MockMvc, Spring Security test) for every combination: Basic with and without CSRF, session with and
  without CSRF, a cross-site form post, an anonymous request.
- Done when: those tests pass and the Dashboard-style Basic calls are unchanged.

### Phase 3: REST authorisation levels
- Add the read/write/admin annotations and apply them to the endpoints the console uses.
- Extend the existing `*ApplicationTest` classes with an allowed and a refused case per level.
- Done when: `WebServiceAdmin` and `ALL` still reach everything, and `ReadBlueConsole` can read but not change.
- Done: `@IkasanRead` (28 endpoints), `@IkasanWrite` (12 mappings on 11 methods), `@IkasanAdmin` (16) in
  `org.ikasan.rest.module.security`. `RestEndpointLevelsTest` pins the list. Error, exclusion, filter, file filter and
  module version searches are read; replay and resubmission are write. The `GET` scheduler trigger-now endpoint is read by
  decision: it changes state but is a `GET`, so a CSRF token does not protect it.

### Phase 4: Fill the REST gaps
- `GET /rest/user/current`: name and authorities of the logged-in user. Never returns the password.
- Fix the gaps found when checking configuration create and the single wiretap event lookup.
- Update `rest/rest-module/readme.md` with the new endpoints.
- Done when: every row of the feature mapping table has an endpoint with tests.
- Done: `GET /rest/user/current` (`UserApplication`, read level) returns the name and sorted authorities only.
  `GET /rest/wiretap/event/{identifier}` (read level) returns one event with its payload, or 404 when it does not exist
  or belongs to another module; `HibernateWiretapDao.findById` no longer throws for an unknown identifier.
  Configuration create needed no change: a test pins that `PUT` stores a configuration that was not stored before.

### Phase 5: New console shell
- Add the template engine (see D1) and a new console under a new path (see D3), next to the old one.
- Login and logout pages, page layout, navigation filtered by `/rest/user/current`, the stylesheet.
- `api.js`: a `fetch` wrapper that sends the CSRF header and `X-Requested-With`, sends the user to login on `401`, and shows errors.
- No inline scripts or styles, so the CSP can be tightened to `default-src 'self'`.
- Front-end test harness (see "Front-end tests" below) with the first tests: login, logout, wrong password, navigation per role.
- Done when: a user can log in to the new console, see the navigation for their role, and log out, and the
  front-end tests for that pass.
- Done: the console is in `webconsole/jar`, package `org.ikasan.web.console`, with templates and assets under
  `ikasan-console/` on the classpath. `thymeleaf-spring6` 3.1.5 (the version Spring Boot 4.1 uses) is set up by
  hand and only resolves `console/*` views, so it cannot take over JSP view names. The security chain:
  `/console/**` needs a login (the REST calls decide what each user sees), anonymous requests go to
  `/console/login`, the console's login form sends `ikasan-console` so that success and failure return to the
  console, and `/console/**` gets the CSP `default-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self';
  frame-ancestors 'self'` (other pages keep `script-src 'self'`). The four page entries are placeholders that link to
  the JSP pages until phase 6. Browser tests: `webconsole/ui-tests`, profile `webconsole-ui-tests`, 14 tests.
  Not added to `.travis.yml`: Chromium needs system libraries the Travis image may lack, and this could not be
  checked from here.
- Found: Ikasan refuses a login for a user with no authority at all. `UserService.grantAuthority` adds the
  authority to the shared `User` role, so the JSP console gives it to every user with that role; user management
  is not ported (D6), so this is only noted.

### Phase 6: Migrate the pages
One commit per area, in this order. Each area adds its front-end tests and is compared in a browser against the old page:
1. Modules, flows and flow elements: state, start/stop/pause/resume, startup type, configuration, wiretap triggers.
2. Wiretap event search, results, event detail with payload.
3. System events and scheduler.

Done when: every row of the feature mapping table, except the decommissioned user pages and housekeeping buttons, works in the new console
for each role, and is covered by front-end tests.

- Done (1, modules): `/console/modules` shows the module, a flow (`?flow=`) or a flow element (`?flow=&element=`).
  Flow control, startup type, module, flow, component and invoker configuration (typed fields; lists and maps as
  JSON), and wiretap triggers. Module activation is shown to admin-level users only, because `/activator` is admin
  level. Pages that have moved run `assets/js/pages/{id}.js` from the shared page template. The header now wraps on
  narrow screens. Browser tests: `ModulesPageTest`, 15 tests.
- Done (1, follow-up): the flow page lists its components by step, from the consumer, each router route in full
  before the next, with what comes next. Each component's page shows its step, the components before and after it,
  its own configuration and its invoker configuration. The browser test module has a second flow, `Order Flow`
  (consumer, filter, configurable converter, router, two producers), to test this. `ModulesPageTest`, 17 tests.
- Found: on H2 2.x, saving a stored configuration fails unless the JDBC URL has `NON_KEYWORDS=VALUE` (Hibernate
  writes the `Value` column unquoted). Most archetypes set it; the builder-pattern sample and some archetypes do
  not, so configuration saves fail there in the JSP console too. The browser test module sets it. Not fixed here.
- Not ported: the JSP flow element page showed the invoker type, which `/rest/metadata` does not return.
- Done (2, wiretap): `/console/wiretap` searches by flow, component, event id, payload id, payload content and
  time, newest first, 20, 50 or 100 a page. The search is kept in the address bar, so reload, back and the link
  back from an event keep it. One event (`?event=`) shows its details and payload; JSON and XML payloads are
  indented in the browser (the JSP page did this only for XML, and failed for valid XML) and can be shown as stored.
  Payloads are always shown as text. Browser tests: `WiretapPageTest`, 7 tests, with events stored through
  `WiretapService` by the test module.
- Done (3, system events and scheduler): `/console/system-events` searches by subject, action and user (exact
  matches, as the REST API does) and time, newest first, a page at a time. `/console/scheduler` shows whether the
  scheduler is running, in standby or shut down, and its triggers with schedule, next and previous run; write-level
  users can put it in standby (after a confirmation) and resume it. New read-level endpoint
  `GET /rest/scheduler/status` with tests and readme entry. Every page has now moved, so the placeholder page and
  `ConsolePage.jspConsolePath` are gone. Browser tests: `SystemEventsPageTest` 4, `SchedulerPageTest` 4; 44 in all.
- Phase 6 is done: every row of the feature mapping table except the decommissioned ones works in the new console
  and is covered by browser tests for the read, write and admin roles. The JSP console still runs beside it until
  phase 7.
- Done (restyle, after review): the console uses Bootstrap 5.3 from the `org.webjars:bootstrap` jar, served by the
  module under `/console/assets/vendor/bootstrap/` (nothing comes from a CDN; the version folder is read from the jar).
  The console CSP gains `img-src 'self' data:`, because Bootstrap draws check marks and arrows in form controls as
  `data:` SVG images. Sections are cards; forms that are not the point of a page fold away in a `<details>` and show
  their current value when closed: startup type, flow and module configuration, the invoker configuration and the
  add-trigger form. The component page shows, in order: where the component sits (step, previous, next) and its
  wiretaps, the folded invoker configuration, the component configuration, then the trigger list. The flow page has a
  Wiretap column. Navigation collapses behind a menu button on narrow screens. Browser tests: 46.
- Done (changes, after review): every change (save, delete, flow actions, activation, triggers, scheduler standby)
  is sent to REST and, when it succeeds, the whole page is reloaded and read again from REST (`assets/js/actions.js`).
  A short message is kept over the reload in session storage, and the section the user worked in is opened again.
  When a change is refused the page is not reloaded: the input stays and the error is shown. List parameters are
  edited as rows of text items and map parameters as key = value rows, checked in the browser (no empty items, no
  missing or repeated keys, whole numbers) and sent as text, which is what `List<String>`/`Map<String,String>`
  parameters hold. A component's triggers come from `GET /rest/wiretap/triggers` (every trigger in the module,
  filtered to the component) and are listed with location (before or after), type and time to live. A component can
  have four: log before, log after, wiretap before, wiretap after, each added with its own button, which is shown
  only while the component does not have that trigger; wiretap triggers always get a time to live of 720 minutes. Deleting a trigger asks first.
  Each configuration shows whether it is stored in the database: the REST API returns the same configuration either
  way, and only stored parameters carry a database `id`. The heading says stored, partly stored or not stored, the
  configuration id is shown above the form, and "Delete stored configuration" is offered only when something is
  stored. Parameter ids are not shown, but they are sent back unchanged on save: the server uses them to update the
  stored rows.
  Browser tests: 49.
- Found, not fixed (REST, pre-existing): `PUT /rest/configuration` answers 500 with no message when a list or map
  holds anything but text, and stores part of the configuration before failing. `PUT /rest/wiretap/trigger` accepts
  `wiretapJob` with no time to live, and the trigger is then listed as `LogWiretap`. It also creates a second
  trigger of the same kind (log or wiretap) in the same place (before or after) on the same component, which should
  not be allowed. The console sends none of these: it offers only the triggers a component does not have yet.

### Front-end tests
- **Tool:** Playwright for Java, run from JUnit, driving headless Chromium. It keeps the build Maven-only: no Node.js toolchain.
- **What runs:** a small Spring Boot test application with an in-memory H2 database, a test flow and seeded users
  for each role (`ALL`, `WriteBlueConsole`, `ReadBlueConsole`, no console role).
- **What is covered:**
  - each page and action, per role (an action hidden or refused for a read-only user);
  - CSRF: a state change without the token is refused;
  - no Basic prompt: an unauthenticated console call gets `401` without `WWW-Authenticate`;
  - no console errors and no CSP violations on any page.
- **Where:** a test-only module under `webconsole/`, in a Maven profile (`webconsole-ui-tests`), because Playwright downloads
  its browser on first run. Phase 5 checks whether CI can run it and, if so, adds it to `.travis.yml`.

### Phase 7: Decommission the JSP console
- Delete the JSPs, Web Flow definitions, the 7 controllers, `command/*`, `converter/*`, the Web Flow services,
  `web/security/*`, `jquery-*`, `ikasan.js` and the jQuery UI theme.
- Remove `spring-webflow`, `spring-js`, `spring-js-resources`, `spring-binding`, `spring-security-taglibs`, JSTL, Jasper and
  `thymeleaf-spring5` from the webconsole poms, `ikasan-eip-standalone`, `ikasan-eip-standalone-bom` and the root pom.
- Redirect the old entry URLs (`/`, `/home.htm`, `/login.jsp`) to the new console. Other `.htm` URLs return 404.
- Done when: `mvn dependency:tree` for a sample module shows none of the removed artifacts, no `*.jsp` or jQuery file is
  left in the repository, the full CI build and the archetype build pass, and a dependency scan shows the CVEs gone.
- Done (code): the JSPs, Web Flow definitions, jQuery files, the 7 controllers, `command/*`, `converter/*`,
  `service/*`, `web/security/*`, `springapp-servlet-boot.xml` and the `messages`/`errors` bundles are deleted.
  `IkasanWebAutoConfiguration` keeps its name (the builder imports it) and only imports the console configuration.
- Done (dependencies): the artifacts listed above are gone from the webconsole poms, `ikasan-eip-standalone`,
  `ikasan-eip-standalone-bom`, the builder and the root pom. `spring-security-access` stays: the REST module uses it.
  `ikasan-webconsole-boot-war` stays as an artifact with no content (D5), so module poms that list it still build.
  The builder-pattern sample's dependency tree has none of the removed artifacts.
- Done (addresses): the console moved from `/console/` to the root of the module's context path, where the JSP
  console was: `/login`, `/modules`, `/wiretap`, `/system-events`, `/scheduler`, and its files under `/assets/`.
  The welcome page is gone: a login and `/` go to `/modules`, which shows the module and its flows. Only the four
  pages are mapped, so the module's other addresses at the root are not taken; the security chain lists the same
  pages (`WebSecurityConfig.CONSOLE_PAGES`) to give them the strict CSP and to let any logged-in user open them, and
  a browser test checks every page against it. Other addresses keep `script-src 'self'` and still need a console
  authority. Old addresses: `/home.htm` needs a login and redirects to `/modules`; `/login.jsp` redirects to
  `/login` without one; other old addresses return 404. A failed login goes to `/login?error`, a logout to
  `/login?logout`. The login form no longer sends the `ikasan-console` marker. `/css/**`, `/images/**` and `/js/**`
  are no longer open without a login (they only served the JSP console).
- Done (REST API link): the navigation ends with "REST API", which opens springdoc's Swagger UI page in a new tab.
  It follows `springdoc.swagger-ui.path` and is left out when `springdoc.swagger-ui.enabled=false`.
- Checked: rest-module (290), webconsole jar (15), builder (255) and browser tests (53) pass, the full build compiles,
  and the builder-pattern sample starts, lands on `/modules` after login and opens Swagger UI. A Grype scan of the
  sample jar before and after this phase: the 20 findings in Java libraries (Tomcat, Jackson, log4j-api,
  commons-lang, jasypt) are unchanged and unrelated; the 16 jQuery 1.4.2 and jQuery UI 1.7.2 advisories are gone; the
  removed Maven artifacts had none. Not run here: the archetype build (its failsafe plugin is not in the local
  repository).

### Phase 8: Documentation and upgrade notes
- Replace `webconsole/docs/IkasanManagementConsoleGuide.doc` with a Markdown guide.
- Upgrade note: removed URLs, removed dependencies, new REST endpoints, the role levels, the moved configuration classes,
  CSRF now required for session calls.
- Upgrade note: user management pages and the wiretap and system event housekeeping buttons are gone from the module console.
- Update `MODULES.md`, `ARCHITECTURE.md` and `AGENTS.md`.
- `AGENTS.md`: note that `.settings.xml` only works on Travis (its `localRepository` is `/home/travis/.m2/repository`);
  local builds use the developer's own `~/.m2/settings.xml` and JDK 25 (`JAVA_HOME=$(/usr/libexec/java_home -v 25)` on macOS).
- Done (guide): [console-guide.md](console-guide.md) replaces the Word guide, which is deleted. It covers login, the
  read/write/admin levels, each page, configuration (stored or not, when a change takes effect), wiretap triggers,
  settings and what is not in the console. Its screenshots in `images/` were taken from the browser-test module
  (`ConsoleTestModule`, which seeds wiretap and system events) with Playwright at 1280x800.
- Done (upgrade notes): a "Web console replaced" section at the top of the root `UpgradePath.md`: old and new
  addresses, the login and CSRF changes, what each authority allows before and after, removed features, the REST
  additions and browser-session rules, and the removed, moved and added classes and dependencies.
- Done (repository docs): `MODULES.md` links the guide; `ARCHITECTURE.md` shows the console in the module map and the
  deployment diagram, with a short description of the console and the shared security chain; `AGENTS.md` has the
  local build note, rows for the console and security, and gotchas for the browser tests and the console's
  scripts. The Developer Guide's quick start no longer mentions the old home page and says its screenshots show the
  JSP console.
- Checked: every relative link and anchor in the changed Markdown files resolves. No code changed in this phase.

### Phase 9: Browser tests in CI
- Run the Playwright browser tests (`webconsole/ui-tests`) in Travis, so a console regression fails the build.
- Done: a new build-stage job, "Console Browser Tests", next to "Build and CI Tests". It installs the modules the
  tests need with `-DskipTests -am`, installs Chromium and its Linux system libraries, then runs `verify` on the
  ui-tests module. Running in its own job keeps the main job's time and log as they were.
- Done: the ui-tests pom has an `exec-maven-plugin` execution, `install-chromium`, that runs Playwright's CLI
  (`install --with-deps chromium`) from the test classpath, so the Playwright version always matches the tests.
  It is not bound to a phase. `blockSystemExit` stops the CLI's `System.exit` from ending Maven; a failed install
  still fails the build.
- Done: Travis caches `$HOME/.cache/ms-playwright`, so Chromium is downloaded once.
- Checked locally: the job's three commands pass (53 tests); the logs total about 380 KB, well under the 4 MB limit.
  The job itself can only be checked on Travis.

## Decisions (accepted)

| | Decision |
|---|---|
| D1 | Thymeleaf with `thymeleaf-spring6`, used only for layout, login and the CSRF meta tag. Phase 5 first checks it runs on Spring 7 / Boot 4; if not, static HTML. |
| D2 | The read/write/admin levels above. `ReadBlueConsole` loses flow start/stop. |
| D3 | The new console lives at `/console/`, next to the old one until phase 7; phase 7 moves it to the root. |
| D4 | The shared security and transaction configuration moves to `rest/rest-module`. |
| D5 | The artifact IDs `ikasan-webconsole-jar` and `ikasan-webconsole-boot-war` stay. |
| D6 | No user management in the new console. |

## Risks

- **No tests for the current console.** Mitigation: the per-area browser comparison in phase 6, and security tests in phase 2 before any UI change.
- **Security regressions** in the merged filter chain. Mitigation: the phase 2 test matrix runs in CI.
- **Downstream modules** that use `.htm` URLs, extend the JSPs or import `org.ikasan.web.*` classes. Mitigation: upgrade notes; check the samples and archetypes in phase 7.
- **Thymeleaf on Spring 7.** Only `thymeleaf-spring5` is in the local repository today. Mitigation: check in phase 5; D1 has a fallback.
- **Dashboard compatibility.** Mitigation: REST changes are additive, and Basic calls are covered by the phase 2 and 3 tests.
