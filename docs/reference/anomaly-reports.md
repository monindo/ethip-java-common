# Anomaly reports

Reference. The format of the report lines that ethip-client and ethip-server write with `anomalyReports(true)`. To
turn the reports on and to send one, read the guide "Report a protocol anomaly" of
[ethip-java-client](https://github.com/monindo/ethip-java-client/blob/main/docs/how-to/report-a-protocol-anomaly.md)
or of [ethip-java-server](https://github.com/monindo/ethip-java-server/blob/main/docs/how-to/report-a-protocol-anomaly.md).

## The line

| Item | Value |
|---|---|
| Logger | `System.Logger` named `com.monindo.protocol.ethip.anomaly` |
| Level | `WARNING` |
| Start | `EtherNet/IP anomaly report <id> (<event type>).` |
| Then | a link to the issue form of the library, with the signature in the title, and the request to paste the line |
| End | the report, as one JSON object on the same line |
| Characters | printable ASCII only; no line break |

A report with `"security": true` has no issue link. Its line asks to send the line privately, as the security policy
of the library tells.

## Diagnostic event and exception

| Where | What it holds |
|---|---|
| Detail of the diagnostic event | its usual text, then `(report <id>)` |
| Message of a `MalformedMessageException` of the client | its usual text, then `(report <id>)`, when the service data of a reply does not decode |

Neither holds octets of the message.

## Report

| Key | Type | Content |
|---|---|---|
| `schema` | text | `ethip-anomaly/1` |
| `id` | text | 8 hexadecimal digits, random |
| `signature` | text | see [Signature](#signature) |
| `security` | boolean | true when an unchecked exception escaped the library code |
| `time` | text | ISO 8601 time, UTC |
| `library` | object | artifact name and version, for example `"ethip-common": "0.2.0"` |
| `java` | text | the Java runtime version |
| `os` | text | the name of the operating system, at most 40 characters |
| `role` | text | `client` or `server` |
| `transport` | text | `tcp` or `udp` |
| `settings` | object | the settings that change decoding: `acceptRepliesWithoutReplyBit` (client); `ignoreDataAfterTagWrite` and `keyCheck` (server) |
| `event` | object | see [Event](#event) |
| `peer` | object | see [Peer](#peer); absent when nothing is known |
| `frames` | array | one message, see [Frames](#frames) |
| `occurrences` | number | how many times the anomaly occurred since the last line |

## Event

| Key | Content |
|---|---|
| `type` | the diagnostic event type: `SECURITY_MALFORMED`, `SECURITY_UNMATCHED` or `HANDLER_ERROR` |
| `stage` | where decoding stopped: `encapsulation`, `cpf`, `cip`, `path`, `service`, `io` or `transaction` |
| `frame` | the index of the message in `frames`: always 0 |
| `message` | the detail of the diagnostic event, without the report id |
| `command` | the encapsulation command, for example `send-rr-data`; absent when the header does not decode |
| `cip` | `request` or `reply`; absent when there is no Message Router message |
| `service` | the CIP service, for example `read-tag` or `forward-open`; `service-<hex>` for a code without a name |
| `site` | with `security: true` only: the class and method where the exception started |
| `stack` | with `security: true` only: at most 16 frames of the library code |

| Stage | Meaning |
|---|---|
| `encapsulation` | the 24-octet header, or a command that is not expected here |
| `cpf` | the item list |
| `cip` | the Message Router header: service code, reply bit, path size or status |
| `path` | the request path |
| `service` | the data of the service |
| `io` | a class 1 datagram |
| `transaction` | a message that decodes, but that matches no request |

## Peer

| Key | Content |
|---|---|
| `address` | `192.0.2.<n>:<port>`: the address of the peer, replaced |
| `vendorId` | the vendor id of the peer |
| `deviceType`, `productCode`, `revision`, `productName` | the client only: the identity that ListIdentity gave |

The client knows the identity of a device after `identify` or `discover`. The server knows the vendor id that the
originator gave in a connection request.

## Frames

| Key | Content |
|---|---|
| `dir` | `in`: the library received the message |
| `t` | 0 |
| `layer` | `encapsulation` (a TCP or UDP message, header included), `io` (a class 1 datagram) or `cip` (a Message Router reply alone) |
| `hex` | the octets after redaction, in lowercase hexadecimal |
| `sha256` | the SHA-256 hash of these octets |
| `redacted` | the ranges that the library changed: `offset`, `length` and `why` |

| `why` | What the library wrote in the range |
|---|---|
| `address` | a documentation address (192.0.2.0/24) in place of an IP address; `x` in place of the characters of a port segment link |
| `symbol` | `x` in place of each printable character of a tag name or other symbol; a `Program:` prefix stays |
| `service-data` | zeros in place of attribute values, structure values, data segments, PCCC data and the data of unknown services |
| `io-data` | zeros in place of the process data of a class 1 datagram; the sequence count stays |

The message keeps its length. Numbers stay: class, instance and attribute ids, values of elementary tags, status
codes, connection ids, connection parameters, electronic keys, serial numbers and the identity of the device.

## Limits

| Limit | Value |
|---|---|
| Lines for one signature and one vendor | 1, then 1 an hour with the count of occurrences |
| Lines in one minute | 10 |
| Signatures kept | 256 |
| Message length | 8192 octets; a longer message gives no line |
| Text fields | 64 characters, printable ASCII |

## Signature

The signature has four parts: `<stage>/<event type>/<service>/<hash>`, for example
`cip/SECURITY_MALFORMED/get-attribute-single/3f2a`.

- `<service>` is the CIP service; without one, the encapsulation command; without one, `-`.
- `<hash>` is the first 4 hexadecimal digits of the SHA-256 hash of the event type, the stage, the command, the CIP
  direction, the service and the message. In the message, each run of digits counts as one `#`.

Two reports with the same signature describe the same anomaly.
