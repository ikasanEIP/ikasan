![Problem Domain](ikasaneip/developer/docs/quickstart-images/Ikasan-title-transparent.png)
# Upgrade Path

> **Note:** This page covers the console's Modules page renamed Flows (IKASAN-2854), the payload size limit for
> wiretap and message history (IKASAN-2849), the payload size limit for errors (IKASAN-2722), the console's errors and
> exclusions pages (IKASAN-2843), the replacement of the web console (IKASAN-2840) and the upgrade from 3.2.0 to 3.3.0.
> Upgrade notes for the other releases (3.3.x through 5.1.x) have not been written yet.
> Until they are, use the git history and release tags (`ikasaneip-x.y.z`) to identify changes between versions.

## Console Modules page renamed Flows (IKASAN-2854)

The console's Modules page, which lists the module's flows, is now called **Flows** and is at `/flows`. The old
address, `/modules`, redirects to it with the same query, so links such as `/modules?flow=…&element=…` still open the
same flow or component. After login, and at the module's root, the console now opens `/flows`. No REST endpoint
changes. A module with its own copy of the console's security settings must list `/flows`, and should let a logged-in
user reach `/modules` so that the redirect works; `WebSecurityConfig` in `ikasan-rest-module` does both.

## Payload size limit for wiretap and message history (IKASAN-2849)

This change is on the 5.1.x line (version 5.1.1-SNAPSHOT when it was made).

### Summary
Wiretaps, message history snapshots and the logging wiretap job no longer store the whole payload as text. Before,
a wiretap or snapshot on a large payload turned all of it into a string in the flow's thread, and could run the
module out of memory. The same limit now applies as for errors (IKASAN-2722).

See the [wiretap readme](ikasaneip/wiretap/Readme.md#payload-size) for the details.

### Behaviour changes
- **Payload text over 5 MiB is cut.** It ends with `...[truncated: stored N of M bytes]` (or `characters`). This
  applies to the output of registered and per-component wiretap serialisers too.
- **File transfer payloads over the limit are stored as a summary.** For `DefaultPayload` (SFTP and FTP) and
  `FilePayload` over the limit, or of unknown size, the wiretap holds the payload id, attributes (such as
  `fileName`) and size, not the content. Files within the limit are stored as before.
- **A wiretap no longer fails the flow** when the payload cannot be turned into text. The event is stored with
  `[payload of type <class> not stored: <exception>]` and the failure is logged.
- **A null payload** is stored as `null` instead of failing with a `NullPointerException`.
- **The logging wiretap job's line has changed.** It is now
  `event=[identifier=…, relatedIdentifier=…, timestamp=…, payload=…]`, with the payload text limited, instead of the
  flow event's `toString()`.

### Configuration
Two new properties, both optional. They apply to wiretap, message history and the logging wiretap job:

| Property | Default |
|---|---|
| `ikasan.wiretap.payload.persist` | `true` |
| `ikasan.wiretap.payload.max-size` | `5242880` (5 MiB); zero or less means no limit |

To keep the old behaviour, set `ikasan.wiretap.payload.max-size=0`.

### Code and dependencies
- **New default method:** `PayloadSummary.getPayloadSize()`, which returns `-1` when the size is not known.
  `DefaultPayload` and `FilePayload` implement it.
- **New class:** `org.ikasan.wiretap.serialiser.PayloadTextLimiter`. `WiretapSerialiserService` has a new constructor
  that takes one; the existing constructor applies no limit.
- `WiretapEventFactoryDefaultImpl` has a new setter, `setPayloadTextLimiter`. `LoggingEventJob` has a new constructor
  that takes the wiretap serialiser.
- `ikasan-wiretap` now depends on `ikasan-spec-event`.
- No database change.

## Payload size limit for errors (IKASAN-2722)

This change is on the 5.1.x line (version 5.1.1-SNAPSHOT when it was made).

### Summary
When a flow fails on a large payload, the error reporting service no longer stores the whole payload with the error.
Before, it serialised the payload and also turned it into text, using about 13 times the payload's size in memory.
A large file failing in an SFTP producer could run the module out of memory, and the original error was lost.

See the [error reporting readme](ikasaneip/error-reporting/README.md) for the details.

### Behaviour changes
- **Payloads over 5 MiB are no longer stored in full.** The serialised form (`Event`) is not stored, and the text
  (`EventAsString`) is cut to 5 MiB and ends with `...[truncated: stored N of M bytes]` (or `characters`). A payload
  of a type other than `byte[]` or `String` that is over the limit is stored as the text
  `[payload of type <class> not stored: larger than <limit> bytes]`.
- **File transfer payloads are stored as a summary.** For `DefaultPayload` (SFTP and FTP) and `FilePayload`, the
  error holds the payload id, attributes (such as `fileName`) and size, not the file content, whatever its size.
- **`byte[]` payloads are stored as their decoded text.** Before, `EventAsString` held the array's `toString()`, such
  as `[B@1b6d3586`.
- **Recording the payload no longer stops the error from being recorded.** If the payload cannot be serialised or
  turned into text, the error is stored without it and the failure is logged, and the flow's exception action
  (retry, stop, exclude) is applied. Before, the serialisation failure escaped from the error reporting service.

### Configuration
Two new properties, both optional:

| Property | Default |
|---|---|
| `ikasan.error-reporting.payload.persist` | `true` |
| `ikasan.error-reporting.payload.max-size` | `5242880` (5 MiB); zero or less means no limit |

To keep the old behaviour for payloads other than file transfer payloads, set
`ikasan.error-reporting.payload.max-size=0`.

### Code and dependencies
- **New spec interface:** `org.ikasan.spec.event.PayloadSummary`, in `ikasan-spec-event`. A payload that implements
  it is stored with an error as its summary. `ikasan-filetransfer-common` now depends on `ikasan-spec-event`.
- **New method:** `GenericKryoToBytesSerialiser.serialise(T source, int maxBytes)` serialises within a limit and
  returns `null` when the object does not fit.
- `ErrorReportingServiceDefaultImpl` and `ErrorReportingServiceFactoryDefaultImpl` have new setters,
  `setPersistPayload(boolean)` and `setMaxPayloadSize(int)`.
- No database change.

## Errors and exclusions in the console (IKASAN-2843)

This change is on the 5.1.x line (version 5.1.1-SNAPSHOT when it was made), after IKASAN-2840 below.

### Summary
The console has two new pages, **Errors** (`/errors`) and **Exclusions** (`/exclusions`). Users can search the
module's errors, search its exclusions, resubmit or ignore an exclusion, and see what was resubmitted or ignored, by
whom and when. Both pages show whether an error or exclusion has been harvested to the Dashboard. See
[Errors](ikasaneip/webconsole/docs/console-guide.md#7-errors) and
[Exclusions](ikasaneip/webconsole/docs/console-guide.md#8-exclusions) in the console guide.

No module needs a code change. The pages need the read level; resubmitting and ignoring need the write level
(`WriteBlueConsole`, `WebServiceAdmin` or `ALL`), as through REST.

The console does not resubmit or ignore an exclusion that has been harvested: it must be actioned from the Dashboard,
which is not told about what is done in the module. The REST endpoint still accepts it, for the Dashboard.

### Resubmission records the user who asked for it
`PUT /rest/resubmission` now records one user for both the exclusion action (shown on the console's Actioned tab)
and the system event:

| Call | Before | Now |
|---|---|---|
| From the console (logged-in session) | action: the logged-in user; system event: `userName` from the body | both: the logged-in user. `userName` in the body is ignored. |
| HTTP Basic, as the Dashboard calls | action: the Basic account; system event: `userName` from the body | both: `userName` from the body, or the Basic account when it is missing or blank |

So when the Dashboard resubmits or ignores an exclusion for one of its users, the module's exclusion action now records
that user instead of the Dashboard's service account. Paths, payloads and status codes are unchanged.

### REST API
Added, all at the read level:
- `GET /rest/error/{uri}`: one error.
- `GET /rest/error/uris?uri=…&uri=…`: the errors with the given uris, at most 100 at once, without stack traces or
  events.
- `GET /rest/exclusion/{errorUri}`: one exclusion.
- `GET /rest/exclusion/action/`: a paged search of resubmitted and ignored exclusions, without their events.
- `GET /rest/exclusion/action/{errorUri}`: one resubmitted or ignored exclusion, with its event.

The single lookups answer `404` when the module holds no such item. The [REST API readme](ikasaneip/rest/rest-module/readme.md)
describes them. The existing searches, `GET /rest/error/` and `GET /rest/exclusion/`, are unchanged; the readme now
documents them, including the `harvested` and `harvestedDateTime` fields they already returned.

The `componentName` filter of `GET /rest/exclusion/` has never worked, because an exclusion does not hold its
component. It is unchanged, and no longer documented: find an exclusion's component through its error (`errorUri`).

### Code and dependencies
- **New spec interface:** `org.ikasan.spec.hospital.service.ExclusionEventActionSearchService`, a paged search of
  exclusion actions, implemented by `ExclusionEventActionSearchServiceImpl` and set up by `HospitalAutoConfiguration`.
  `ikasan-spec-hospital` now depends on `ikasan-spec-search`.
- **`HospitalDao`** has a new method, `find(…)`, for that search. A module with its own `HospitalDao` implementation
  must add it.
- `ikasan-hospital` now depends on `ikasan-persistence`.
- **Fixed:** `HibernateErrorReportingServiceDao.find(List<String> uris)` failed with "LogicalConnectionManagedImpl is
  closed" when it was called outside a transaction. It now works there too.

## Web console replaced (IKASAN-2840)

This change is on the 5.1.x line (version 5.1.1-SNAPSHOT when it was made).

### Summary
The JSP console (the "blue console") is replaced by a new console that is served at the same place, the root of the
module's context path. The new console does all its work through the module's REST API from the browser. JSP,
Spring Web Flow, JSTL, Jasper and the bundled jQuery 1.4.2 and jQuery UI 1.7.2 are removed from Ikasan; the jQuery
files alone carried 16 published security advisories.

How to use the new console: [console-guide.md](ikasaneip/webconsole/docs/console-guide.md).

Most modules need no code change: the artifacts `ikasan-webconsole-jar` and `ikasan-webconsole-boot-war` keep their
names, and module poms that list them still build. Read on if the module, its users or the tools around it rely on
the old console's addresses, on Ikasan's JSP support, or on calling the REST API from a browser.

### Addresses
| Old address | Now |
|---|---|
| `/`, `/home.htm` | redirect to `/flows` |
| `/login.jsp` | redirects to `/login`, the new login page |
| `/modules/*.htm` (module, flow, flow element, startup control, triggers, configuration) | `/flows`, `/flows?flow=…`, `/flows?flow=…&element=…` |
| `/events/*.htm` (wiretap search, results, event, pretty payload) | `/wiretap`, `/wiretap?event=…` |
| `/admin/systemEvents/*.htm` | `/system-events` |
| `/admin/viewScheduler.htm`, `/admin/schedulerStandby.htm`, `/admin/schedulerResume.htm` | `/scheduler` |
| `/admin/admin.htm`, `/admin/users/*.htm` | removed (see below) |
| `/css/**`, `/images/**`, `/js/**` | removed |

Every other old `.htm` address returns 404. Bookmarks to old pages must be changed by hand: apart from the three
redirects above, nothing maps an old address to a new one.

Login and logout:
- The login form posts to `/j_spring_security_check` (with `j_username` and `j_password`) and logout is a POST to
  `/j_spring_security_logout`, as before. The login now needs the CSRF token, like the logout already did; the login
  page includes it. A custom login page must send the `_csrf` field too.
- After login the user goes to `/flows`. A failed login goes to `/login?error`, a logout to `/login?logout`.
- `/css/**`, `/images/**` and `/js/**` were reachable without logging in. They are gone, and if a module serves its own
  files there, they now need a login. Add them to `ikasan.additional.unsecured.endpoint` to keep them open.

### Users and authorities
The authorities are unchanged, but what they allow has changed:

| Authority | Before | Now |
|---|---|---|
| `ReadBlueConsole` | console pages, including starting and stopping flows; no REST access | read level: every console page and the REST endpoints that only read. Can no longer start or stop flows. |
| `WriteBlueConsole` | console pages; no REST access | write level: also flow control, startup types, configuration, wiretap triggers, scheduler standby and resume, replay and resubmission, in the console and through REST |
| `WebServiceAdmin`, `ALL` | everything | everything (admin level), unchanged |

The [REST API readme](ikasaneip/rest/rest-module/readme.md#authorisation-levels) lists the level of every endpoint.

Give users who must keep starting and stopping flows the `WriteBlueConsole` authority.

### Features removed
- **User management pages**: creating, deleting, enabling and disabling users, changing passwords, granting and
  revoking authorities. The users and authorities themselves stay and login works as before. Manage them with the
  Ikasan Dashboard or in the module's security tables.
- **Wiretap and system event housekeeping buttons.** The scheduled housekeeping jobs still run.

### REST API
Existing endpoints, payloads and HTTP Basic access are unchanged, so the Dashboard and other machine clients keep
working. Added:
- `GET /rest/user/current`: the logged-in user's name and authorities.
- `GET /rest/wiretap/event/{identifier}`: one wiretap event with its payload.
- `GET /rest/scheduler/status`: whether the scheduler is running, in standby or shut down.
- Console authorities can now call the endpoints of their level (see above).

Calling the REST API from a browser that is logged in to the module (with the session cookie and no `Authorization`
header) has new rules. Before, `/rest/**` was exempt from CSRF checks:
- `POST`, `PUT` and `DELETE` requests must send the CSRF token in the `X-CSRF-TOKEN` header. Requests that carry an
  `Authorization` header, such as HTTP Basic, do not need it.
- `POST` requests with a content type an HTML form can send (`application/x-www-form-urlencoded`,
  `multipart/form-data`, `text/plain`) get `415`.
- Requests with `X-Requested-With: XMLHttpRequest` get `401` without a `WWW-Authenticate` header when not logged
  in, so the browser does not show its own login prompt.

The session cookie is sent with `SameSite=Lax` unless the module sets `server.servlet.session.cookie.same-site`. Set
`server.servlet.session.cookie.secure=true` when the module is served over HTTPS.

The **REST API** link in the console opens springdoc's Swagger UI (`/swagger-ui.html`). Set
`springdoc.swagger-ui.enabled=false` to turn it off.

### Code and dependencies
For modules that extend the console or depend on Ikasan's web libraries:
- **Removed classes:** everything in `org.ikasan.web.controller`, `org.ikasan.web.command`, `org.ikasan.web.converter`,
  `org.ikasan.web.service` and `org.ikasan.web.security`, and the `springapp-servlet-boot.xml` Spring file.
  `org.ikasan.web.IkasanWebAutoConfiguration` stays and now sets up only the new console.
- **Moved classes:** the security filter chain, `org.ikasan.web.WebSecurityConfig`, is now
  `org.ikasan.rest.module.security.WebSecurityConfig` in `ikasan-rest-module`. The security services and the
  authentication provider moved to `org.ikasan.rest.module.security.IkasanSecurityConfiguration`, and
  `security-service-boot-conf.xml` to `ikasan-rest-module`. Bean names are unchanged.
- **Removed dependencies** (from Ikasan's poms and the `ikasan-eip-standalone` BOM): `spring-webflow`, `spring-js`,
  `spring-binding`, `spring-security-taglibs`, `jakarta.servlet.jsp.jstl-api`, `jakarta.servlet.jsp.jstl`,
  `tomcat-embed-jasper` and `thymeleaf-spring5`. A module with its own JSPs must now declare `tomcat-embed-jasper`
  (and JSTL, if it uses it) itself.
- **Added dependencies:** `thymeleaf-spring6` and `org.webjars:bootstrap`, used by the new console.
- `ikasan-webconsole-boot-war` is now an empty artifact. It is kept only so that module poms that list it still build;
  it can be removed from them.
- The new console uses Thymeleaf for its own views only (view names `console/*`), so it does not affect a module's
  own view resolution.

## 3.2.0 to 3.3.0

### Summary
This section details the changes required to migrate from Ikasaneip-3.2.0 to Ikasaneip-3.3.0.
This is not a comprehensive list of all changes in the release, but a guide to how to upgrade from one version to the next.

### Required Changes

#### Builder Fluent API
##### Change Summary
Previous versions of the fluent API allowed for evaluation constructs such as ```when(..)``` and ```otherwise(..)``` to be specified in any order.
To simplify and aid reading of the fluent API the ```otherwise(...)``` must now be the last construct, and no longer requires a further ```.build()``` specification to create the route.

##### Upgrade Steps
This change will potentially cause compilation errors on previous versions of Ikasan. 
This can be resolved by simply re-ordering the ```otherwise(..)``` to be the last option 
in the list of ```when(..)``` statements.

Additionally, the ```.build()``` is not longer required and can be removed.
