# ethip-java-common

[![Maven](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.monindo.com%2Fcom%2Fmonindo%2Fprotocol%2Fethip-common%2Fmaven-metadata.xml&label=maven.monindo.com)](https://maven.monindo.com/com/monindo/protocol/ethip-common/maven-metadata.xml)
[![Javadoc](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.monindo.com%2Fcom%2Fmonindo%2Fprotocol%2Fethip-common%2Fmaven-metadata.xml&label=Javadoc&color=blue)](https://maven.monindo.com/com/monindo/protocol/ethip-common/0.2.0/javadoc/index.html)
[![SBOM](https://img.shields.io/badge/SBOM-CycloneDX-blue)](https://maven.monindo.com/com/monindo/protocol/ethip-common/0.2.0/ethip-common-0.2.0-cyclonedx.json)
[![Licence](https://img.shields.io/github/license/monindo/ethip-java-common)](LICENSE)
[![Java 21](https://img.shields.io/badge/Java-21%2B-orange)](https://openjdk.org/projects/jdk/21/)

The shared layer of the EtherNet/IP and CIP libraries: CIP types, status codes, paths, tag names, transport and
diagnostics. It is part of the [Monindo protocol libraries](#monindo-protocol-libraries).

`com.monindo.protocol:ethip-common` · Java 21 or later · AGPL-3.0-only · no runtime dependency outside the JDK

**Tested through the client and the server:** see the compatibility matrices of
[ethip-java-client](https://github.com/monindo/ethip-java-client/blob/main/docs/reference/compatibility.md) and
[ethip-java-server](https://github.com/monindo/ethip-java-server/blob/main/docs/reference/compatibility.md).

## Good at

- One set of CIP values, paths, identifiers and status codes for the client and the server.
- Checked values: identifiers, paths and tag names are validated when you create them.
- Defensive decoding: each length is checked before use, and a malformed message fails with one typed exception.
- Typed exceptions that tell a CIP error, an encapsulation error, a timeout and a closed connection apart.
- No runtime dependency outside the JDK.

## Good to know

- Version 0.x: the API can change before 1.0.
- Applications do not add this library themselves. The client and the server bring it with them.
- The public types are listed in [Types](docs/reference/types.md).

## Quick start

Add the client or the server, not this library:

- [ethip-java-client](https://github.com/monindo/ethip-java-client#quick-start) to read, write and control a device.
- [ethip-java-server](https://github.com/monindo/ethip-java-server#quick-start) to make your application a device.

## Documentation

| You want to | Read |
|---|---|
| Start from zero | [Work with your first values](docs/tutorials/first-values.md) |
| Read, write and control a device | [ethip-java-client](https://github.com/monindo/ethip-java-client) |
| Make your application a device | [ethip-java-server](https://github.com/monindo/ethip-java-server) |
| Look up the shared types | [Types](docs/reference/types.md) |
| See every public class and method | [Javadoc](https://maven.monindo.com/com/monindo/protocol/ethip-common/0.2.0/javadoc/index.html) |
| See every page | [Documentation](docs/README.md) |
| See what changed in each version | [Changelog](CHANGELOG.md) |

## Tested with

This library is tested through the client and the server. Their compatibility matrices list the third-party
implementations: [ethip-java-client](https://github.com/monindo/ethip-java-client/blob/main/docs/reference/compatibility.md) and
[ethip-java-server](https://github.com/monindo/ethip-java-server/blob/main/docs/reference/compatibility.md).

## Build

You need JDK 21 or later and Maven 3.9 or later. Clone `ethip-java-common`, `ethip-java-client` and
`ethip-java-server` into the same parent directory. Build them in that order. In each repository, run:

```bash
mvn -B install
```

## Security

EtherNet/IP has no authentication and no encryption, and these libraries do not implement CIP Security. The shared
layer checks each length before use and puts no bytes from the network in exception messages. Put your devices in a
protected network zone, and do not expose ports 44818 and 2222 to an office network or to the Internet. The project
does not claim IEC 62443 compliance or certification.

To report a vulnerability, read [SECURITY.md](SECURITY.md). To report a bug or ask for a feature, read
[CONTRIBUTING.md](CONTRIBUTING.md).

## SBOM and signatures

Each release in the Maven repository has an SBOM, in the CycloneDX format. It lists the library and its dependencies,
with their versions and licences. Read the
[SBOM of the latest release](https://maven.monindo.com/com/monindo/protocol/ethip-common/0.2.0/ethip-common-0.2.0-cyclonedx.json).

Monindo signs each file of a release with its release key. The signature of a file is the file with `.asc` added to
its name, in the same folder. The release key:

- User ID: `Monindo <dev@monindo.com>`
- Fingerprint: `9B89 50E0 AE27 1249 B236  D753 7F60 8781 D422 5E28`

To verify the jar of the latest release, download the jar and its signature, get the key from a key server, then
verify the signature:

```bash
URL=https://maven.monindo.com/com/monindo/protocol/ethip-common/0.2.0
curl -fsSLO "$URL/ethip-common-0.2.0.jar"
curl -fsSLO "$URL/ethip-common-0.2.0.jar.asc"
gpg --keyserver hkps://keys.openpgp.org --recv-keys 9B8950E0AE271249B236D7537F608781D4225E28
gpg --verify ethip-common-0.2.0.jar.asc ethip-common-0.2.0.jar
```

gpg must print `Good signature from "Monindo <dev@monindo.com>"`. If it warns that the key is not certified, make
sure that the fingerprint that it prints is the fingerprint above.

## Monindo protocol libraries

Monindo publishes open-source Java libraries and command-line tools for building and industrial automation protocols.
They share one design: Java 21 or later, no third-party runtime dependency in the core libraries, network writes
refused by a server until the application allows them, and tests against independent third-party implementations.

| Protocol | Shared layer | Client | Server | Command line | Other |
|---|---|---|---|---|---|
| BACnet | [bacnet-java-common](https://github.com/monindo/bacnet-java-common) | [bacnet-java-client](https://github.com/monindo/bacnet-java-client) | [bacnet-java-server](https://github.com/monindo/bacnet-java-server) | [bacnet-cli](https://github.com/monindo/bacnet-cli) (`bacnet`) | |
| EtherNet/IP and CIP | [ethip-java-common](https://github.com/monindo/ethip-java-common) | [ethip-java-client](https://github.com/monindo/ethip-java-client) | [ethip-java-server](https://github.com/monindo/ethip-java-server) | [ethip-cli](https://github.com/monindo/ethip-cli) (`ethip`) | |
| Modbus | [modbus-java-common](https://github.com/monindo/modbus-java-common) | [modbus-java-client](https://github.com/monindo/modbus-java-client) | [modbus-java-server](https://github.com/monindo/modbus-java-server) | [modbus-cli](https://github.com/monindo/modbus-cli) (`modbus`) | [modbus-java-serial](https://github.com/monindo/modbus-java-serial) (serial ports) |
| S7comm | [s7comm-java-common](https://github.com/monindo/s7comm-java-common) | [s7comm-java-client](https://github.com/monindo/s7comm-java-client) | [s7comm-java-server](https://github.com/monindo/s7comm-java-server) | [s7comm-cli](https://github.com/monindo/s7comm-cli) (`s7`) | |

## Licence

AGPL-3.0-only. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

EtherNet/IP and CIP are trademarks of ODVA, Inc. This project is not affiliated with or endorsed by ODVA and claims
no conformance.
