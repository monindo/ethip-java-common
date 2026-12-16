/**
 * Common parts of the EtherNet/IP libraries: CIP data types, status and errors, diagnostics. The other packages
 * are internal and exported to the client and server modules only.
 */
@SuppressWarnings("module") // the qualified targets are built after this module
module com.monindo.protocol.ethip.common {
    exports com.monindo.protocol.ethip;
    exports com.monindo.protocol.ethip.diagnostics;

    exports com.monindo.protocol.ethip.codec to com.monindo.protocol.ethip.client, com.monindo.protocol.ethip.server;
    exports com.monindo.protocol.ethip.registry to com.monindo.protocol.ethip.client,
            com.monindo.protocol.ethip.server;
    exports com.monindo.protocol.ethip.support to com.monindo.protocol.ethip.client,
            com.monindo.protocol.ethip.server;
    exports com.monindo.protocol.ethip.transport to com.monindo.protocol.ethip.client,
            com.monindo.protocol.ethip.server;
}
