# Changelog

The changes in each released version of this library, the most recent first. Each version also has a release page on
GitHub, with how to get the files and how to verify them.

## 0.2.2 - 2026-12-30

- The code of the library did not change since 0.2.1. This release keeps the same version as the other ethip libraries.

## 0.2.1 - 2026-12-28

- Fix: a BOOL whose type code gives its bit number, such as `0x03C1` for bit 3, now decodes. Before, the read of a BOOL
  at bit 1 to 7 of its octet failed.
- Changed behaviour: `CipPath.Logical` refuses a class or an attribute above `0xFFFF` with `IllegalArgumentException`.
  Before, the library wrote a path that is not valid.
- Security: the library closes a connection as soon as the length field announces a message above the limit. Before, it
  first made a buffer of that size.
- The "Protocol anomaly" issue form no longer asks for the report of `ethip probe`. That report now holds the
  addresses, names and values of a device.
- No type or method was added or removed.

## 0.2.0 - 2026-12-25

- Changed behaviour: `CipValue.Floating` refuses a finite REAL value that is too large, such as `1e39`. It throws
  `IllegalArgumentException`. Before, the value became infinity on the network.
- NaN, the infinities and values that round to the largest REAL stay accepted. An LREAL accepts any `double`.
- Security: a failure while the library handles one datagram no longer closes the UDP socket. The library reports it as
  a `HANDLER_ERROR` event.
- Security: a failure while one connection closes no longer stops the network thread.
- Security: cancelled timers no longer stay in memory until their deadline.
- Fix: work that the network thread accepted always runs, also when the client or the server closes.
- New tutorial "Work with your first values". It needs no network and no device.
- No type or method was added or removed.

## 0.1.3 - 2026-12-22

- No change to the public API or to the behaviour of the library. Only internal code that ethip-client and
  ethip-server use changed.
- The library moved from Maven Central to the Maven repository `https://maven.monindo.com`. The Maven coordinates are
  the same. Maven Central does not get this version.
- The README links to the Javadoc and the SBOM on `https://maven.monindo.com`. It tells how to verify a signature.
- The "Protocol anomaly" issue form has a new optional field for the report of `ethip probe`.

## 0.1.2 - 2026-12-19

- New: the shared code of the protocol anomaly reports. ethip-client and ethip-server write these reports when the
  application sets `anomalyReports(true)`. The public API did not change.
- New reference page `docs/reference/anomaly-reports.md`: the format `ethip-anomaly/1`, its fields, its redaction and
  its limits. `CONTRIBUTING.md` and a new "Protocol anomaly" issue form tell how to send a report.
- Security: a report removes IP addresses, tag names, attribute values, structure values and I/O data from the message.
  Numbers stay. A report about an exception inside the library asks for private disclosure, not an issue.
- The API documentation is complete. Each public type gives its ranges, defaults and exceptions, and the examples run
  as tests. The published pages no longer show the internal packages `codec`, `registry`, `support` and `transport`.
- `CHANGELOG.md` lists the changes of each version. The README links to it.
- Security: the build for Maven Central no longer runs on GitHub. GitHub keeps no build provenance attestation for the
  jars of this version.

## 0.1.1 - 2026-12-16

- No change to the code or the tests.
- Maven Central has the library as `com.monindo.protocol:ethip-common:0.1.1`. Its pom now gives the project page and a
  developer contact.
- A GitHub workflow builds and tests the release tag for Maven Central. GitHub keeps a build provenance attestation for
  each jar.
- Security: every file on Maven Central has a signature from the release key `9B8950E0AE271249B236D7537F608781D4225E28`.

## 0.1.0 - 2026-12-16

- First public release.
- CIP values: the elementary types, structures and tag values. A value outside the range of its type is refused.
- Addresses: checked class, instance, attribute and service identifiers, CIP paths, tag names, routes through a chassis
  and the device identity.
- CIP and encapsulation status, with one exception type for each kind of failure.
- The encapsulation and CIP codecs and the TCP and UDP transport that the client and the server use.
- Diagnostic events and statistics. Event details are bounded and escaped.
- Security: every queue, table and decoder has a limit.
