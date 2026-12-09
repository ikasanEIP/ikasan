# Console browser tests

Browser tests of the module console, served at the root of the module's context path. They start a test module, log in with a browser and check
what each user sees and can do. They use [Playwright for Java](https://playwright.dev/java/) with headless Chromium,
run from JUnit, so no Node.js toolchain is needed.

## Running

The module is only in the build with the `webconsole-ui-tests` profile. Install the modules it depends on first, then:

```bash
mvn --file ikasaneip/pom.xml install -Pci,webconsole-ui-tests -pl webconsole/ui-tests
```

On the first run Playwright downloads Chromium (about 150 MB) to its cache (`~/Library/Caches/ms-playwright` on
macOS, `~/.cache/ms-playwright` on Linux). On Linux, Chromium also needs some system libraries. The `install-chromium`
execution installs Chromium and, on Linux, those libraries (through `sudo apt-get`):

```bash
mvn --file ikasaneip/pom.xml exec:java@install-chromium -Pci,webconsole-ui-tests -pl webconsole/ui-tests
```

## In CI

GitHub Actions runs these tests in the "Console Browser Tests" job (see
[.github/workflows/integration-tests.yml](../../../.github/workflows/integration-tests.yml)). The job installs the
modules the tests need without running their tests, runs `exec:java@install-chromium`, then runs `verify` on this
module. Chromium (`~/.cache/ms-playwright`) is cached per Playwright version. A failing browser test fails the job,
and the test reports are uploaded as a workflow artifact.

## What runs

- `ConsoleTestModule` starts a module with one scheduled flow, an in-memory H2 database and the context path
  `/ui-test`. It creates one user per console role:

  | User | Authority |
  |---|---|
  | `admin` | `ALL` (created by the database set-up) |
  | `operator` | `WriteBlueConsole` |
  | `viewer` | `ReadBlueConsole` |
  | `outsider` | an authority the console does not use |

- `ConsoleBrowser` is a JUnit rule that gives each test a fresh browser context. It fails the test if the page logs
  an error, including a Content Security Policy violation, unless the test expects it.
- `ConsoleShellTest` covers login, logout, navigation per role, the CSRF token, the `401` without a login prompt,
  and the Content Security Policy.

## Writing a test

Add a test class with `@Rule public ConsoleBrowser browser = new ConsoleBrowser();`, then use `browser.login(VIEWER)`
and Playwright's locators and assertions. Prefer roles and labels (`getByRole`, `getByLabel`) over CSS selectors.
