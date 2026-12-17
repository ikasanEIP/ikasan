![IKASAN](developer/docs/quickstart-images/Ikasan-title-transparent.png)

# Ikasan Module Index

One entry per directory under `ikasaneip/`.
- **Purpose** comes from each module's `pom.xml` (`<name>` / `<description>`) and its main classes.
- **Docs** links to the module's README, or shows "none" if it has none.
- **Build** shows which Maven profiles in [pom.xml](pom.xml) include the module (see [Build profiles](#build-profiles)).

[Back to README](../README.md)

## Categories

| Category | Meaning |
|---|---|
| API | Interfaces and contracts (`org.ikasan.spec.*`) that other modules implement |
| Core | The flow and module runtime, and the builder API used to assemble them |
| Service | Operational services bound to modules and flows (recovery, exclusion, replay, ...) |
| Component | Ready-made flow components and endpoints |
| Platform | Packaging, persistence and transaction setup for running integration modules |
| Management | REST, CLI and web interfaces for managing running modules |
| OOTB | Out-of-the-box integration modules shipped with Ikasan |
| Tooling | Developer tools, test harness and archetypes |
| Sample | Example integration modules |
| Docs | Documentation only, no code |

## API

| Module | Artifact | Purpose | Docs |
|---|---|---|---|
| [spec](spec) | `ikasan-spec` | Specification contracts. Sub-modules: `component`, `component-factory`, `event`, `flow`, `metadata`, `module`, `monitor`, `recoveryManager`, `service`, and `uber` (all specs in one package) | none (only [spec/event](spec/event/Readme.md) and [spec/service/security](spec/service/security/README.md)) |

## Core

| Module | Artifact | Purpose | Docs |
|---|---|---|---|
| [flow](flow) | `ikasan-flow` | Flow implementation (`visitorPatternFlow`): `VisitingInvokerFlow` and a `*FlowElementInvoker` for each component type | none |
| [module](module) | `ikasan-module` | Module implementation: `SimpleModule`, `AbstractModule`, module services and startup control | [README.md](module/README.md) |
| [builder](builder) | `ikasan-builder-parent` | Fluent builder API for modules, flows and components (`jar`), plus Spring factories (`spring`) | [builder/jar/IkasanBuilderOverview.md](builder/jar/IkasanBuilderOverview.md) |
| [component-factory](component-factory) | `ikasan-component-factory` | Spring component factories, mainly for JMS consumers and producers. **Only built by the `core-and-components` profile** | none |
| [scheduler](scheduler) | `ikasan-scheduler` | Scheduler implementation (`SchedulerFactory`, `ScheduledJobFactory`) used by scheduled components. Compiles for Java 17 (it sets its own compiler level) | none |
| [transaction](transaction) | `ikasan-transaction` | Transaction support: `arjuna` and `spring` (JTA) | none |
| [serialiser](serialiser) | `ikasan-serialiser` | Default serialiser and converters | none |
| [marshaller](marshaller) | `ikasan-marshaller` | Data marshallers (`xml-marshaller`) | [Readme.md](marshaller/Readme.md) |
| [persistence](persistence) | `ikasan-persistence` | General persistence support, including in-doubt transaction DAOs | none |
| [system-event](system-event) | `ikasan-system-event` | System event model, DAO and service | none |
| [version](version) | `ikasan-version` | Ikasan version details | [Readme.md](version/Readme.md) |
| [compatibility](compatibility) | `ikasan-compatibility` | Compatibility components for Ikasan `0.8.x` (JMS map converters) | none |

## Services

| Module | Artifact | Purpose | Docs |
|---|---|---|---|
| [recovery-manager](recovery-manager) | `ikasan-recovery-manager` | Recovery manager implementation, driven by a schedule | [Readme.md](recovery-manager/Readme.md) |
| [exclusion](exclusion) | `ikasan-exclusion-service` | Default exclusion service | none |
| [error-reporting](error-reporting) | `ikasan-error-reporting-service` | Default error reporting service | [README.md](error-reporting/README.md) |
| [hospital](hospital) | `ikasan-hospital` | Hospital service (resubmission of excluded events) | [Readme.md](hospital/Readme.md) |
| [replay](replay) | `ikasan-replay` | Replay service | [Readme.md](replay/Readme.md) |
| [wiretap](wiretap) | `ikasan-wiretap` | Flow wiretap | [Readme.md](wiretap/Readme.md) |
| [configuration-service](configuration-service) | `ikasan-configuration-service` | Default configuration service | [Readme.md](configuration-service/Readme.md) |
| [monitor](monitor) | `ikasan-monitor` | Monitor implementations | [Readme.md](monitor/Readme.md) |
| [housekeeping](housekeeping) | `ikasan-housekeeping-parent` | Housekeeping service (`core`, `module`) | [Readme.md](housekeeping/Readme.md) |
| [harvesting](harvesting) | `ikasan-harvesting` | Harvesting service | [Readme.md](harvesting/Readme.md) |
| [topology](topology) | `ikasan-topology` | Topology and metadata | [README.md](topology/README.md) |
| [security](security) | `ikasan-security-parent` | Security: `common`, `db`, `ldap`, `rest`, `service` | [README.md](security/README.md) |

## Components

| Module | Artifact | Purpose | Docs |
|---|---|---|---|
| [component](component) | `ikasan-component` | Off-the-shelf components: `converter`, `endpoint`, `filter`, `router`, `splitter`, `validator` | [Readme.md](component/Readme.md) |

### Endpoints (`component/endpoint`)

| Module | Artifact | Docs |
|---|---|---|
| [amazon-s3-endpoint](component/endpoint/amazon-s3-endpoint) | `ikasan-amazon-s3-endpoint` | [Readme.md](component/endpoint/amazon-s3-endpoint/Readme.md) |
| [big-queue](component/endpoint/big-queue) | `ikasan-big-queue` | [README.md](component/endpoint/big-queue/README.md) |
| [email-endpoint](component/endpoint/email-endpoint) | `ikasan-email-endpoint` | none |
| [filetransfer](component/endpoint/filetransfer) | `ikasan-filetransfer` | [ftp/consumer.md](component/endpoint/filetransfer/ftp/consumer.md), [sftp/consumer.md](component/endpoint/filetransfer/sftp/consumer.md) |
| [jms-client](component/endpoint/jms-client) | `ikasan-jms-client` | [consumer.md](component/endpoint/jms-client/consumer.md) |
| [jms-spring](component/endpoint/jms-spring) | `ikasan-jms-spring` | none |
| [jms-spring-arjuna](component/endpoint/jms-spring-arjuna) | `ikasan-jms-spring-arjuna` | [consumer.md](component/endpoint/jms-spring-arjuna/consumer.md) |
| [kafka-client-reactive](component/endpoint/kafka-client-reactive) | `ikasan-kafka-client-reactive` | [KafkaConsumer.md](component/endpoint/kafka-client-reactive/KafkaConsumer.md) |
| [mongo-endpoint](component/endpoint/mongo-endpoint) | `ikasan-mongo-endpoint` | [Readme.md](component/endpoint/mongo-endpoint/Readme.md) |
| [mongo4-endpoint](component/endpoint/mongo4-endpoint) | `ikasan-mongo4-endpoint` | [Readme.md](component/endpoint/mongo4-endpoint/Readme.md) |
| [mongo5-endpoint](component/endpoint/mongo5-endpoint) | `ikasan-mongo5-endpoint` | [Readme.md](component/endpoint/mongo5-endpoint/Readme.md) |
| [mongo-endpoint-test](component/endpoint/mongo-endpoint-test) | `ikasan-mongo-endpoint-test` | none |
| [pulsar](component/endpoint/pulsar) | `ikasan-pulsar-endpoint` | [README.md](component/endpoint/pulsar/README.md) |
| [quartz-schedule](component/endpoint/quartz-schedule) | `ikasan-quartz-endpoint` | [Readme.md](component/endpoint/quartz-schedule/Readme.md) |
| [test-endpoint](component/endpoint/test-endpoint) | `ikasan-test-endpoint` | [Readme.md](component/endpoint/test-endpoint/Readme.md) |
| [utility-endpoint](component/endpoint/utility-endpoint) | `ikasan-utility-endpoint` | none |

## Platform

| Module | Artifact | Purpose | Docs |
|---|---|---|---|
| [platform/ikasan-eip-standalone](platform/ikasan-eip-standalone) | `ikasan-eip-standalone` | Standalone Ikasan EIP packaging (no main sources) | none |
| [platform/ikasan-eip-standalone-bom](platform/ikasan-eip-standalone-bom) | `ikasan-eip-standalone-bom` | Bill of materials for the standalone platform | none |
| [platform/ikasan-setup](platform/ikasan-setup) | `ikasan-setup` | Database changelogs (Liquibase) and provider configuration | none |
| [platform/ikasan-standalone-persistence](platform/ikasan-standalone-persistence) | `ikasan-standalone-persistence` | Datasource configuration | none |
| [platform/ikasan-h2-standalone-persistence](platform/ikasan-h2-standalone-persistence) | `ikasan-h2-standalone-persistence` | H2 datasource configuration | none |
| [platform/ikasan-h2-backup](platform/ikasan-h2-backup) | `ikasan-h2-backup` | H2 database backup | [readme.md](platform/ikasan-h2-backup/readme.md) |
| [platform/ikasan-migration](platform/ikasan-migration) | `ikasan-migration` | Migration tools (H2 extract) | none |
| [platform/ikasan-spring-resource](platform/ikasan-spring-resource) | `ikasan-spring-resource` | Shared Spring transaction configuration and pointcuts | none |

## Management

| Module | Artifact | Purpose | Docs |
|---|---|---|---|
| [rest](rest) | `ikasan-rest` | REST endpoints exposed by each module and the module's security filter chain (`rest-module`), and a client for the dashboard (`rest-dashboard-client`) | [rest-module/readme.md](rest/rest-module/readme.md), [rest-dashboard-client/Readme.md](rest/rest-dashboard-client/Readme.md) |
| [cli](cli) | `ikasan-cli` | Spring Shell based CLI (`shell`), including H2 migration operations | [shell/jar/Readme.md](cli/shell/jar/Readme.md) |
| [webconsole](webconsole) | `webconsole` | Web console: the browser console at the module's root, a client of the REST API (`jar`), the empty `boot-war` artifact kept for existing module poms, and the browser tests (`ui-tests`, `webconsole-ui-tests` profile only) | [docs/console-guide.md](webconsole/docs/console-guide.md), [ui-tests/README.md](webconsole/ui-tests/README.md) |

## OOTB (out of the box)

| Module | Artifact | Purpose | Docs |
|---|---|---|---|
| [ootb/module/scheduler-agent](ootb/module/scheduler-agent) | `scheduler-agent-parent` | Scheduler agent integration module | [docs/readme.md](ootb/module/scheduler-agent/docs/readme.md), [Enterprise Scheduler agent docs](visualisation/ikasan-scheduler/agent/readme.md) |
| [ootb/module/data-sharing](ootb/module/data-sharing) | `ikasan-data-sharing-parent` | Data sharing integration module | [README.md](ootb/module/data-sharing/README.md) |
| [ootb/rest/scheduler-agent-rest-module](ootb/rest/scheduler-agent-rest-module) | `scheduler-agent-ikasan-rest-module` | Scheduler agent REST module | [readme.md](ootb/rest/scheduler-agent-rest-module/readme.md) |
| [ootb/rest/scheduler-agent-rest-dashboard-client](ootb/rest/scheduler-agent-rest-dashboard-client) | `ikasan-scheduler-agent-rest-dashboard-client` | Scheduler agent client for the dashboard | [Readme.md](ootb/rest/scheduler-agent-rest-dashboard-client/Readme.md) |
| [ootb/service/dry-run-service](ootb/service/dry-run-service) | `dry-run-service` | Dry run mode service | none |
| [ootb/service/scheduled-process-service](ootb/service/scheduled-process-service) | `scheduled-process-service` | Scheduled process event service | none |

## Tooling

| Module | Artifact | Purpose | Docs |
|---|---|---|---|
| [developer](developer) | `ikasan-developer` | Developer guides (`docs`), Maven archetypes (`mvn-archetype`), Maven tools (`mvn-util`), Eclipse settings (`eclipse`) | [docs/Readme.md](developer/docs/Readme.md), [mvn-archetype/Readme.md](developer/mvn-archetype/Readme.md), [mvn-util/Readme.md](developer/mvn-util/Readme.md) |
| [test](test) | `ikasan-test` | Test harness for flows (`org.ikasan.testharness`: flow expectations, JMS helpers) | none |

## Samples

| Module | Purpose | Docs |
|---|---|---|
| [sample/spring-boot](sample/spring-boot) | Spring Boot sample integration modules: `bigqueue`, `builder-pattern`, `file`, `ftp-jms`, `jms`, `kafka-reactive-jms`, `pulsar`, `scheduled`, `sftp-jms` | [README.md](sample/spring-boot/README.md) (each sample has its own README) |
| [sample/non-functional](sample/non-functional) | Non-functional and stress test modules (H2 server and transaction failure scenarios, recovery manager, component performance, encrypted properties) | [nft-recovery-manager/README.md](sample/non-functional/nft-recovery-manager/README.md) only |

## Documentation only

| Directory | Contents |
|---|---|
| [visualisation](visualisation) | User and developer docs for the Ikasan Dashboard and Enterprise Scheduler ([readme.md](visualisation/readme.md)). The source code for these applications is not in this repository |
| [documentation](documentation) | Legacy DocBook guides, not built ([README.md](documentation/README.md)) |
| [license](license) | Licence and copyright texts ([README.txt](license/README.txt)) |

## Build profiles

The profiles are defined in [pom.xml](pom.xml).

| Profile | Active by default | Modules |
|---|---|---|
| `all` | yes | Every module above except `component-factory` and `sample`. Used to deploy snapshots to OSS |
| `ci` | yes | Same as `all`. Used by CI |
| `samples` | no | `sample`. Name it with `ci` (`-Pci,samples`) to build everything. Not deployed to OSS |
| `core-and-components` | no | `spec`, `system-event`, `module`, `scheduler`, `housekeeping`, `serialiser`, `exclusion`, `error-reporting`, `recovery-manager`, `flow`, `configuration-service`, `wiretap`, `security`, `test`, `monitor`, `marshaller`, `component`, `component-factory`, `platform`, `builder`, `compatibility`, `replay`, `persistence`, `cli`, `version` |
| `top-level-services-and-applications` | no | `platform`, `hospital`, `webconsole`, `topology`, `developer`, `sample`, `transaction` |
| `release-sign-artifacts` | no | GPG signing for release deployment |

The `archetype-it` profile is defined separately in [developer/mvn-archetype/pom.xml](developer/mvn-archetype/pom.xml).
The `webconsole-ui-tests` profile, defined in [webconsole/pom.xml](webconsole/pom.xml), adds the console's browser tests. CI runs them in a separate job.
The sample modules can also be built on their own, once the rest of the build is installed: `mvn --file sample/pom.xml install`.
CI runs their tests in the GitHub Actions job "Sample Tests".
