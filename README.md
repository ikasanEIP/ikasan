![Problem Domain](ikasaneip/developer/docs/quickstart-images/Ikasan-title-transparent.png)

# Ikasan Enterprise Integration Platform

Ikasan is an open source Enterprise Integration Platform (EIP) for Java. You build **integration modules**,
each holding one or more **flows**. A flow is a chain of **components** (consumers, converters, translators,
splitters, routers, filters, brokers, producers) based on standard integration patterns.
Operational services such as recovery, exclusion, hospital (resubmission), replay, wiretap and configuration
are bound to every flow automatically.

See [A Quick Overview](./QuickOverview.md) for the main concepts, and [ARCHITECTURE.md](./ARCHITECTURE.md) for how the runtime works.

## Building from source

Prerequisites: JDK 25 or later and Maven 3.9.x (see [Developer Pre-Requisites](ikasaneip/developer/docs/DeveloperPreRequisites.md)).

The Maven build lives under `ikasaneip/`. To build and run the tests as CI does (see [build.yml](.github/workflows/build.yml)):

```bash
mvn --file ikasaneip/pom.xml --settings .settings.xml clean install -Pci
```

To build without running the tests:

```bash
mvn --file ikasaneip/pom.xml --settings .settings.xml clean install -Pci -DskipTests
```

## Repository layout

| Path | Contents |
|---|---|
| `ikasaneip/spec` | Public API interfaces (flows, components, services) |
| `ikasaneip/flow`, `module`, `builder`, `component-factory` | Core runtime and the fluent builder API |
| `ikasaneip/component` | Ready-made components, including endpoints (JMS, FTP/SFTP, Kafka, Pulsar, Mongo, S3 and others) |
| `ikasaneip/hospital`, `replay`, `wiretap`, `exclusion`, `error-reporting`, `recovery-manager`, ... | Operational services bound to flows |
| `ikasaneip/platform` | Standalone Spring Boot runtime and persistence setup |
| `ikasaneip/ootb` | Out-of-the-box modules, including the scheduler agent |
| `ikasaneip/developer` | Developer guides, Maven archetypes and IDE settings |
| `ikasaneip/sample` | Sample integration modules |
| `ikasaneip/visualisation` | Documentation for the Dashboard and Enterprise Scheduler |

Every module is listed in the [Module Index](ikasaneip/MODULES.md). AI agents and new contributors should also read [AGENTS.md](AGENTS.md).

## Contributing

See [CONTRIBUTING.md](./CONTRIBUTING.md).

## Documentation

- Introduction
    - [A Quick Overview](./QuickOverview.md)
    
- Services
    - [Ikasan Hospital Service](ikasaneip/hospital/Readme.md)
    - [Replay Service](ikasaneip/replay/Readme.md)
    - [Wiretap Service](ikasaneip/wiretap/Readme.md)
    - [Configuration Service](ikasaneip/configuration-service/Readme.md)
    - [Monitoring Service](ikasaneip/monitor/Readme.md)
    
- Developer
    - [Developer Pre-Requisites](ikasaneip/developer/docs/DeveloperPreRequisites.md) 
    - [Developer Guide](ikasaneip/developer/docs/DeveloperGuide.md) 
    - [Component Guide](ikasaneip/component/Readme.md)
    - [Dashboard Guide](ikasaneip/visualisation/dashboard/README.md)
    - [Dashboard and Enterprise Scheduler Guides](ikasaneip/visualisation/readme.md)
    - [Upgrade Path](./UpgradePath.md) - steps required to upgrade between Ikasan versions (currently 3.2 to 3.3 only)
    
 - Samples overview
    - [spring-boot-builder-pattern](ikasaneip/sample/spring-boot/builder-pattern/README.md)
    - [spring-boot-file](ikasaneip/sample/spring-boot/file/README.md)
    - [spring-boot-jms](ikasaneip/sample/spring-boot/jms/README.md)
    - [spring-boot-ftp-jms](ikasaneip/sample/spring-boot/ftp-jms/README.md)
    - [spring-boot-sftp-jms](ikasaneip/sample/spring-boot/sftp-jms/README.md)
    - [spring-boot-bigqueue](ikasaneip/sample/spring-boot/bigqueue/README.md)
    - [spring-boot-kafka-reactive-jms](ikasaneip/sample/spring-boot/kafka-reactive-jms/README.md)
    - [spring-boot-pulsar](ikasaneip/sample/spring-boot/pulsar/README.md)
    - [spring-boot-scheduled](ikasaneip/sample/spring-boot/scheduled/README.md)
