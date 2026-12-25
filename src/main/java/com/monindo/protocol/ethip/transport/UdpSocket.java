package com.monindo.protocol.ethip.transport;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.StandardProtocolFamily;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.nio.channels.MembershipKey;
import java.nio.channels.SelectionKey;
import java.util.function.BiConsumer;

/** One bound UDP socket. Loop thread only, except {@link #localAddress()}. */
public final class UdpSocket implements EventLoop.Handler {

    /** Largest datagram that is read; longer ones are cut and then fail to decode. */
    public static final int MAX_DATAGRAM = 2_048;
    private static final int PER_WAKEUP = 64;

    private final EventLoop loop;
    private final DatagramChannel channel;
    private final InetSocketAddress local;
    private final BiConsumer<InetSocketAddress, byte[]> receiver;
    private final ByteBuffer buffer = ByteBuffer.allocate(MAX_DATAGRAM);

    private UdpSocket(EventLoop loop, DatagramChannel channel, BiConsumer<InetSocketAddress, byte[]> receiver)
            throws IOException {
        this.loop = loop;
        this.channel = channel;
        this.local = (InetSocketAddress) channel.getLocalAddress();
        this.receiver = receiver;
    }

    /**
     * Opens an IPv4 socket, binds it and registers it for reading.
     *
     * @param loop      the loop that owns the socket
     * @param bind      the local address; port 0 for any free port
     * @param broadcast {@code true} to allow sending to a broadcast address
     * @param receiver  receives the source address and the octets of each datagram, on the loop thread; an
     *                  exception loses this datagram only and is reported as a diagnostic event
     * @return the socket
     * @throws IOException if the socket cannot be opened, configured, bound or registered
     */
    public static UdpSocket open(EventLoop loop, InetSocketAddress bind, boolean broadcast,
            BiConsumer<InetSocketAddress, byte[]> receiver) throws IOException {
        DatagramChannel channel = DatagramChannel.open(StandardProtocolFamily.INET);
        boolean ok = false;
        try {
            channel.configureBlocking(false);
            if (broadcast) {
                channel.setOption(StandardSocketOptions.SO_BROADCAST, true);
            }
            channel.bind(bind);
            UdpSocket socket = new UdpSocket(loop, channel, receiver);
            loop.register(channel, SelectionKey.OP_READ, socket);
            ok = true;
            return socket;
        } finally {
            if (!ok) {
                channel.close();
            }
        }
    }

    /**
     * Receives a multicast group on one interface. The socket must be bound to the wildcard address.
     *
     * @return the membership; drop it to leave the group
     * @param group the multicast group
     * @param on    the interface
     * @throws IOException if the socket cannot join the group
     */
    public MembershipKey join(InetAddress group, NetworkInterface on) throws IOException {
        return channel.join(group, on);
    }

    /**
     * Sends multicast datagrams through one interface, with one TTL.
     *
     * @param interfaceToUse the interface
     * @param ttl            the time to live, 0 to 255
     * @throws IOException if an option cannot be set
     */
    public void multicastThrough(NetworkInterface interfaceToUse, int ttl) throws IOException {
        channel.setOption(StandardSocketOptions.IP_MULTICAST_IF, interfaceToUse);
        channel.setOption(StandardSocketOptions.IP_MULTICAST_TTL, ttl);
    }

    /** {@return the address that the socket is bound to} */
    public InetSocketAddress localAddress() {
        return local;
    }

    /**
     * Sends one datagram. A full socket buffer loses it, as the network may.
     *
     * @param octets the datagram
     * @param to     the destination
     * @throws IOException if the send fails
     */
    public void send(byte[] octets, InetSocketAddress to) throws IOException {
        channel.send(ByteBuffer.wrap(octets), to);
    }

    @Override
    public void ready(SelectionKey key) throws IOException {
        for (int i = 0; i < PER_WAKEUP && channel.isOpen(); i++) {
            buffer.clear();
            InetSocketAddress from = (InetSocketAddress) channel.receive(buffer);
            if (from == null) {
                return;
            }
            byte[] octets = new byte[buffer.position()];
            buffer.flip().get(octets);
            // The socket serves every peer: a defect that one datagram reaches must not close it.
            loop.safely("datagram handler", () -> receiver.accept(from, octets));
        }
    }

    @Override
    public void abort(String reason) {
        close();
    }

    /** Closes the socket. A second call does nothing. */
    public void close() {
        try {
            channel.close();
        } catch (IOException e) {
            buffer.clear();
        }
    }
}
