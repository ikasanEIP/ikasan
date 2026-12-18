# Contributing to Ikasan

## Contributor License Agreement

To get started, <a href="https://www.clahub.com/agreements/ikasanEIP/ikasan">sign the Contributor License Agreement</a>.
A copy of the agreement is also kept in this repository: [docs/CLA/ikasan_CLA.pdf](docs/CLA/ikasan_CLA.pdf).

## Building

Prerequisites and build commands are described in the [README](./README.md#building-from-source) and
[Developer Pre-Requisites](ikasaneip/developer/docs/DeveloperPreRequisites.md).

CI runs in GitHub Actions.

[.github/workflows/build.yml](.github/workflows/build.yml) runs on every push and pull request:
1. **Build and CI Tests** - full build and tests (`-Pci`), without the sample modules
2. **Deploy snapshot to OSS** - on a push to the release branch, deploys the snapshot to OSS Sonatype (`-Pall`)
3. **Release to Maven Central** - on an `ikasaneip-*` tag, signs the release and uploads it to the Central Portal
   (`-Prelease-sign-artifacts`, see [Release.md](ikasaneip/developer/docs/Release.md))

The sample modules are not deployed.

[.github/workflows/integration-tests.yml](.github/workflows/integration-tests.yml) runs three jobs on every push and pull request:
- **Console Browser Tests** - the web console's Playwright tests (`-Pci,webconsole-ui-tests`,
  see [ikasaneip/webconsole/ui-tests/README.md](ikasaneip/webconsole/ui-tests/README.md))
- **Archetype Integration Tests** - generates a project from each Maven archetype and builds it (`-Parchetype-it`,
  see [ikasaneip/developer/mvn-archetype/Readme.md](ikasaneip/developer/mvn-archetype/Readme.md))
- **Sample Tests** - runs the tests of the sample and non-functional modules under `ikasaneip/sample`
  (the `samples` profile)

## Commit messages

Prefix commit messages with the JIRA issue key, for example:

```
IKASAN-1234 short description of the change
```

## Contributor Best Practices

1. Ensure logging output from performing ```mvn clean install``` is kept to an absolute minimum, 
   as we have a 4MB limit on log output on our ci builds. 
2. Ensure the max log level is INFO for all code
3. Likewise ```hibernate.show_sql``` should always be ```false``` 
4. If adding a new component do add a README.md page to explain its configuration and use
5. For each new component ensure this is demonstrated in a sample module / flow. 

## IDE setup

### Using Eclipse

1. Install the latest version of eclipse
2. Launch eclipse and install the m2e plugin, make sure it uses your repo configs 
   (get it from: http://www.eclipse.org/m2e/download/ or install "Maven Integration for Eclipse" from the Eclipse Marketplace)
3. In eclipse preferences Java->Code Style, import the cleanup, templates, and
   formatter configs in [ikasaneip/developer/eclipse](ikasaneip/developer/eclipse).
4. In eclipse preferences Java->Code Style->Code Templates enable the "Automatically add comments"
   checkbox to ensure the standard copyright notice gets added at the top of classes. 
5. Also in code template under Comments -> Types ensure you add your name to the @author tag   
6. In eclipse preferences Java->Editor->Save Actions enable "Additional Actions"
7. Use import on the root pom.xml which will pull in all modules
8. Wait (m2e takes awhile on initial import)

### Using IntelliJ IDEA

Open the root `pom.xml` as a project. The [Developer Guide](ikasaneip/developer/docs/DeveloperGuide.md) uses IntelliJ throughout.
