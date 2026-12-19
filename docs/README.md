# Documentation of ethip-common

This library is the shared layer. Applications use it through ethip-client or ethip-server.

| Page | Type | Content |
|---|---|---|
| [reference/types.md](reference/types.md) | Reference | CIP values, paths, status, exceptions and diagnostics |
| [reference/anomaly-reports.md](reference/anomaly-reports.md) | Reference | The format of the protocol anomaly reports |

To use the library, start with the documentation of ethip-client, to read and write a device,
or of ethip-server, to serve data to other devices.

## Security

EtherNet/IP has no authentication and no encryption. Put your devices in a protected network zone. Do not expose
ports 44818 or 2222 to an office network or to the Internet.
