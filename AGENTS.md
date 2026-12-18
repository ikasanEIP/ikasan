# AGENTS.md

A guide for AI coding agents and new developers working in this repository.
For what Ikasan is, start with the [README](README.md) and [A Quick Overview](QuickOverview.md).
For how the runtime works (event lifecycle, failure handling, transactions), read [ARCHITECTURE.md](ARCHITECTURE.md).

## Repository at a glance

- Ikasan is a Java Enterprise Integration Platform. It is a Maven multi-module build, groupId `org.ikasan`.
- The root [pom.xml](pom.xml) only aggregates `ikasaneip/`. The real build root is [ikasaneip/pom.xml](ikasaneip/pom.xml).
- Every module is listed, with purpose, docs and build profile, in [ikasaneip/MODULES.md](ikasaneip/MODULES.md).
- `ikasaneip/spec` holds the API interfaces (`org.ikasan.spec.*`). Most other modules implement them.
  When changing behaviour, start from the spec interface, then find its implementations.
- The core runtime is `ikasaneip/flow` (flow execution), `ikasaneip/module` and `ikasaneip/builder` (fluent API).
- Release lines are maintained on branches named `<major>.<minor>.x` (for example `5.1.x`). The current version is in [ikasaneip/pom.xml](ikasaneip/pom.xml).

## Toolchain

- **JDK 25 or later.** `ikasaneip/pom.xml` sets `maven.compiler.source`/`target` to 25, and CI runs OpenJDK 26.
- **Maven 3.9.x.** CI uses 3.9.16.
- CI is defined in [.github/workflows/build.yml](.github/workflows/build.yml) (full build, snapshot deploy and release) and
  [.github/workflows/integration-tests.yml](.github/workflows/integration-tests.yml) (console browser tests,
  archetype integration tests and sample tests).
- **Local builds:** `.settings.xml` is written for CI (its `localRepository` is `${user.home}/.m2/repository`).
  Locally, you can leave out `--settings .settings.xml` so Maven uses your own `~/.m2/settings.xml`, and build with JDK 25
  (on macOS: `export JAVA_HOME=$(/usr/libexec/java_home -v 25)`).

## Build commands

These are the commands CI runs, from the repository root:

```bash
# Full build with tests
mvn --file ikasaneip/pom.xml --settings .settings.xml clean install -Dmaven.javadoc.skip=true -Djava.security.egd=file:/dev/./urandom -Pci  -B -V

# Archetype integration tests: install what the archetypes need, then generate and build each archetype
mvn --file ikasaneip/pom.xml --settings .settings.xml clean install -DskipTests -Dmaven.javadoc.skip=true -Pci,archetype-it -pl developer/mvn-archetype -am -B -V
mvn --file ikasaneip/developer/mvn-archetype/pom.xml --settings .settings.xml clean verify -Dmaven.javadoc.skip=true -Djava.security.egd=file:/dev/./urandom -Parchetype-it -B -V

# Console browser tests: install what they need, install Chromium and its system libraries, then run them
mvn --file ikasaneip/pom.xml --settings .settings.xml clean install -DskipTests -Dmaven.javadoc.skip=true -Pci,webconsole-ui-tests -pl webconsole/ui-tests -am -B -V
mvn --file ikasaneip/pom.xml --settings .settings.xml exec:java@install-chromium -Pci,webconsole-ui-tests -pl webconsole/ui-tests -B
mvn --file ikasaneip/pom.xml --settings .settings.xml verify -Dmaven.javadoc.skip=true -Djava.security.egd=file:/dev/./urandom -Pci,webconsole-ui-tests -pl webconsole/ui-tests -B
```

To build one module and the modules it depends on, use Maven's standard `-pl <path> -am` flags with the same
settings and profile. This is not run in CI:

```bash
mvn --file ikasaneip/pom.xml --settings .settings.xml install -Pci -pl flow/visitorPatternFlow -am
```

Build profiles (`all`, `ci`, `core-and-components`, `top-level-services-and-applications`, `release-sign-artifacts`,
`archetype-it`) are described in [ikasaneip/MODULES.md](ikasaneip/MODULES.md#build-profiles).

## Rules

From [CONTRIBUTING.md](CONTRIBUTING.md):
- Keep `mvn clean install` log output to a minimum. CI has a 4 MB log limit.
- Maximum log level is INFO in all code. `hibernate.show_sql` must always be `false`.
- A new component needs a README explaining its configuration and use, and must be shown in a sample module or flow.
- Prefix commit messages with the JIRA key: `IKASAN-1234 short description`.
- Source files carry the Modified BSD licence header used throughout the codebase. Copy it from a neighbouring file.

## Gotchas

- **`component-factory` is not in the default build.** The top-level `ikasaneip/component-factory` module is only
  included by the `core-and-components` profile, not by `all` or `ci`. (`ikasaneip/spec/component-factory` is a different module and is always built.)
- **`scheduler` compiles for Java 17.** `ikasaneip/scheduler/pom.xml` overrides the compiler level that the rest of the build sets to 25.
- **Dashboard and Enterprise Scheduler source is not here.** `ikasaneip/visualisation` contains only documentation
  for these applications. The scheduler *agent* is in this repo, under `ikasaneip/ootb/module/scheduler-agent`.
- **README file names are inconsistent** (`README.md`, `Readme.md`, `readme.md`). Links must match the exact case:
  macOS ignores case, but GitHub and Linux CI do not.
- **`ikasaneip/documentation` is legacy.** It holds old DocBook guides that are not built. Do not update it. Current docs are Markdown next to each module.
- **Several Developer Guide screenshots and listings date from Ikasan 3.1.0.** Check them against the code before relying on them.
- **`sample` is not in the default build.** The `all` and `ci` profiles leave it out, so it is not deployed to OSS.
  Build it with `-Pci,samples`, or on its own with `mvn --file ikasaneip/sample/pom.xml` once the rest is installed.
  CI runs its tests in the GitHub Actions job "Sample Tests".
- **The web console's browser tests are not in the default build.** They need the `webconsole-ui-tests` profile
  (`-Pci,webconsole-ui-tests -pl webconsole/ui-tests`), and Playwright downloads Chromium on the first run.
  CI runs them in the GitHub Actions job "Console Browser Tests".
- **The console's JavaScript has no build step.** Files under `webconsole/jar/src/main/resources/ikasan-console/assets/js`
  are served as they are, as ES modules. Pages must have no inline scripts or styles: the console's Content Security
  Policy blocks them.

## Where to look

| Task | Start here |
|---|---|
| How a flow runs an event | `ikasaneip/flow/visitorPatternFlow` (`VisitingInvokerFlow`, `invoker/*FlowElementInvoker`) |
| Component interfaces | `ikasaneip/spec/component` |
| Ready-made components and endpoints | `ikasaneip/component`, [component/Readme.md](ikasaneip/component/Readme.md) |
| Building flows in code | `ikasaneip/builder`, [IkasanBuilderOverview.md](ikasaneip/builder/jar/IkasanBuilderOverview.md) |
| Error handling services | `ikasaneip/recovery-manager`, `exclusion`, `error-reporting`, `hospital`, `replay` |
| Module REST API | `ikasaneip/rest/rest-module`, [readme.md](ikasaneip/rest/rest-module/readme.md) |
| Security: login, CSRF, REST authorisation levels | `ikasaneip/rest/rest-module` (`org.ikasan.rest.module.security`, `WebSecurityConfig`) |
| Web console (browser pages at the module's root) | `ikasaneip/webconsole/jar` (`org.ikasan.web.console`, `ikasan-console/` resources), [console-guide.md](ikasaneip/webconsole/docs/console-guide.md); browser tests in `ikasaneip/webconsole/ui-tests` ([README](ikasaneip/webconsole/ui-tests/README.md)) |
| Database schema changes | `ikasaneip/platform/ikasan-setup` (Liquibase changelogs) |
| Examples | `ikasaneip/sample/spring-boot` |
| Testing flows | `ikasaneip/test` (test harness) |
