# Documentation of ethip-java-common

This library is the shared layer. Applications use it through ethip-java-client or ethip-java-server. To read and
write a device, start with the documentation of ethip-java-client. To serve data to other devices, start with the
documentation of ethip-java-server.

## Tutorials

| Page | Content |
|---|---|
| [Work with your first values](tutorials/first-values.md) | Name a tag, make its values, read a status and see a refused value |

## Reference

| Page | Content |
|---|---|
| [Types of ethip-common](reference/types.md) | CIP values, paths, status, exceptions and diagnostics |
| [Anomaly reports](reference/anomaly-reports.md) | The format of the protocol anomaly reports |

## Security

EtherNet/IP has no authentication and no encryption. Put your devices in a protected network zone. Do not expose
ports 44818 or 2222 to an office network or to the Internet.

## Maintenance

Each page describes the current code. Update a page when the public API, a default or a behaviour that it describes
changes. `DocsConsistencyTest` checks that every page is in this index and that its links resolve.
