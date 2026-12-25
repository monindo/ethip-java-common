# Types of ethip-common

Reference. Package `com.monindo.protocol.ethip`. All types are immutable.

## Values

| Type | Content |
|---|---|
| `CipType` | elementary types: BOOL, the signed and unsigned integers, REAL, LREAL, BYTE, WORD, DWORD, LWORD |
| `CipValue` | one value: `Bool`, `Integral`, `Floating` or `Structure` (structure handle and raw octets) |
| `TagValue` | one or more values of one type |
| `CipData` | a read-only octet string |

An `Integral` value holds its type and a `long`. A value outside the range of the type is refused.

A `Floating` value holds its type and a `double`. A finite value that is too large for a `REAL`, such as `1e39`, is
refused. NaN and the infinities are accepted. An `LREAL` accepts any `double`.

## Addresses

| Type | Content |
|---|---|
| `ClassId`, `InstanceId`, `AttributeId`, `ServiceCode` | checked identifiers |
| `CipPath` | a list of logical, symbolic, port and data segments |
| `TagName` | a tag name such as `Program:Main.Motor[2].Speed` |
| `Route` | the path through a chassis, for example `Route.backplane(0)` |
| `DeviceIdentity` | vendor id, device type, product code, revision, status, serial number, name and state |

## Status and exceptions

`CipStatus` holds the general status and the extended status words. An unknown number is kept as it is.
All failures are subclasses of `EthipException`:

| Exception | Meaning |
|---|---|
| `CipException` | the device answered with a CIP error status |
| `EncapsulationException` | the device answered with an encapsulation error status |
| `EthipTimeoutException` | no answer arrived in time |
| `ConnectionClosedException` | the connection is closed |
| `OverloadException` | a bound of the library is reached |
| `MalformedMessageException` | a message does not decode |

## Diagnostics

A `DiagnosticListener` receives `DiagnosticEvent` objects. Event types that start with `SECURITY_` report refused,
unexpected or malformed traffic. `Statistics` gives a count for each event type. Event details are bounded and
escaped. They never contain a full message from the network.
