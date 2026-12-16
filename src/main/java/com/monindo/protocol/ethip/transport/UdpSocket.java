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

    private final DatagramChannel channel;
    private final InetSocketAddress local;
    private final BiConsumer<InetSocketAddress, byte[]> receiver;
    private final ByteBuffer buffer = ByteBuffer.allocate(MAX_DATAGRAM);

    private UdpSocket(DatagramChannel channel, BiConsumer<InetSocketAddress, byte[]> receiver) throws IOException {
        this.channel = channel;
        this.local = (InetSocketAddress) channel.getLocalAddress();
        this.receiver = receiver;
    }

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
            UdpSocket socket = new UdpSocket(channel, receiver);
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
     */
    public MembershipKey join(InetAddress group, NetworkInterface on) throws IOException {
        return channel.join(group, on);
    }

    /** Sends multicast datagrams through one interface, with one TTL and without a local copy when not wanted. */
    public void multicastThrough(NetworkInterface interfaceToUse, int ttl) throws IOException {
        channel.setOption(StandardSocketOptions.IP_MULTICAST_IF, interfaceToUse);
        channel.setOption(StandardSocketOptions.IP_MULTICAST_TTL, ttl);
    }

    public InetSocketAddress localAddress() {
        return local;
    }

    /** Sends one datagram. A full socket buffer loses it, as the network may. */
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
            receiver.accept(from, octets);
        }
    }

    @Override
    public void abort(String reason) {
        close();
    }

    public void close() {
        try {
            channel.close();
        } catch (IOException e) {
            buffer.clear();
        }
    }
}
