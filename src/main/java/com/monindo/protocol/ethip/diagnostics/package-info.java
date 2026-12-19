/**
 * Diagnostic events and counters of the EtherNet/IP client and server.
 *
 * <p>The client and the server emit a {@link DiagnosticEvent} when something happens: a request, a reply, a
 * timeout, a session or connection that opens or closes, and traffic that they drop or refuse. Give a
 * {@link DiagnosticListener} to the builder of the client or of the server to receive the events. Ask the client or
 * the server for its {@link Statistics} to read how many events of each type occurred.
 *
 * <p>The event types whose name starts with {@code SECURITY_} report traffic that was refused, dropped or
 * unexpected. Watch them: they show a faulty device, a wrong setting or an attack.
 * {@snippet class=JavadocSnippetsTest region=listener}
 *
 * <p>The listener runs on the callback executor, never on the network thread. A slow or failing listener does not
 * stop the protocol: when the listener does not keep up, the library drops events, and the counters still count
 * them.
 * {@snippet class=JavadocSnippetsTest region=statistics}
 *
 * <p>Event details are short and escaped. They never contain a full message from the network, so you can log
 * them.
 */
package com.monindo.protocol.ethip.diagnostics;
