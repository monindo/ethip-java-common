package com.monindo.protocol.ethip.transport;

import com.monindo.protocol.ethip.MalformedMessageException;
import com.monindo.protocol.ethip.codec.Encapsulation;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SelectionKey;
import java.nio.channels.SocketChannel;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Encapsulation messages over one TCP connection. The length field alone delimits them. Loop thread only.
 */
public final class FramedTcp implements EventLoop.Handler {

    /** The close reason when a message announces more data than {@link Bounds#maxData()}. */
    public static final String TOO_LONG = "message longer than the limit";
    /** The close reason when a message does not arrive whole within {@link Bounds#partialTimeout()}. */
    public static final String NOT_COMPLETED = "message not completed in time";

    private static final int INITIAL_BUFFER = 512;

    /** Receives the messages of one connection. */
    public interface Listener {
        /** The connection is established (client side). */
        default void connected() {
        }

        /**
         * One complete message arrived.
         *
         * @param message the message
         */
        void message(Encapsulation message);

        /**
         * Called once.
         *
         * @param reason why the connection closed, for diagnostics
         */
        void closed(String reason);
    }

    /**
     * Bounds of one connection.
     *
     * @param maxData        largest accepted data length
     * @param maxPendingSend largest number of octets that wait to be sent
     * @param partialTimeout time to finish a started message
     */
    public record Bounds(int maxData, int maxPendingSend, Duration partialTimeout) {
    }

    private final EventLoop loop;
    private final SocketChannel channel;
    private final Bounds bounds;
    private final ArrayDeque<ByteBuffer> pending = new ArrayDeque<>();
    private SelectionKey key;
    private Listener listener;
    private ByteBuffer in = ByteBuffer.allocate(INITIAL_BUFFER).order(ByteOrder.LITTLE_ENDIAN);
    private EventLoop.Timer partialTimer;
    private int pendingOctets;
    private long lastReceived = System.nanoTime();
    private boolean closed;

    private FramedTcp(EventLoop loop, SocketChannel channel, Bounds bounds) {
        this.loop = loop;
        this.channel = channel;
        this.bounds = bounds;
    }

    /**
     * Takes a connected channel.
     *
     * @param loop     the loop that owns the channel
     * @param channel  the channel, connected
     * @param bounds   the bounds of the connection
     * @param listener the receiver of the messages
     * @return the connection, registered for reading
     * @throws IOException if the channel cannot be configured or registered
     */
    public static FramedTcp accepted(EventLoop loop, SocketChannel channel, Bounds bounds, Listener listener)
            throws IOException {
        FramedTcp t = new FramedTcp(loop, channel, bounds);
        t.listener = listener;
        t.configure();
        t.key = loop.register(channel, SelectionKey.OP_READ, t);
        return t;
    }

    /**
     * Starts a non-blocking connect. {@link Listener#connected()} or {@link Listener#closed} follows.
     *
     * @param loop     the loop that owns the channel
     * @param remote   the address of the peer
     * @param bounds   the bounds of the connection
     * @param listener the receiver of the messages
     * @return the connection
     * @throws IOException if the channel cannot be opened, configured or registered, or the connect fails at once
     */
    public static FramedTcp connect(EventLoop loop, InetSocketAddress remote, Bounds bounds, Listener listener)
            throws IOException {
        SocketChannel channel = SocketChannel.open();
        FramedTcp t = new FramedTcp(loop, channel, bounds);
        t.listener = listener;
        boolean ok = false;
        try {
            t.configure();
            boolean now = channel.connect(remote);
            t.key = loop.register(channel, now ? SelectionKey.OP_READ : SelectionKey.OP_CONNECT, t);
            if (now) {
                loop.execute(() -> {
                    if (!t.closed) {
                        t.listener.connected();
                    }
                });
            }
            ok = true;
        } finally {
            if (!ok) {
                channel.close();
            }
        }
        return t;
    }

    private void configure() throws IOException {
        channel.configureBlocking(false);
        channel.setOption(StandardSocketOptions.TCP_NODELAY, true);
    }

    /** {@return the {@link System#nanoTime()} of the last octets received, or of the creation} */
    public long lastReceivedNanos() {
        return lastReceived;
    }

    /** {@return {@code true} after {@link #close(String)}} */
    public boolean isClosed() {
        return closed;
    }

    /**
     * Sends a message, or queues it while the socket is full. The connection closes when the queue would hold more than
     * {@link Bounds#maxPendingSend()} octets, or a write fails. Does nothing on a closed connection.
     *
     * @param message the message
     */
    public void send(Encapsulation message) {
        if (closed) {
            return;
        }
        byte[] octets = message.encode();
        if (pendingOctets + octets.length > bounds.maxPendingSend()) {
            close("send queue full");
            return;
        }
        pendingOctets += octets.length;
        pending.add(ByteBuffer.wrap(octets));
        try {
            flush();
        } catch (IOException e) {
            close("write failed: " + e.getMessage());
        }
    }

    private void flush() throws IOException {
        if (!channel.isConnected()) {
            return;
        }
        ByteBuffer b;
        while ((b = pending.peek()) != null) {
            pendingOctets -= channel.write(b);
            if (b.hasRemaining()) {
                key.interestOps(SelectionKey.OP_READ | SelectionKey.OP_WRITE);
                return;
            }
            pending.poll();
        }
        key.interestOps(SelectionKey.OP_READ);
    }

    @Override
    public void ready(SelectionKey ready) throws IOException {
        if (ready.isConnectable() && channel.finishConnect()) {
            ready.interestOps(SelectionKey.OP_READ);
            flush();
            listener.connected();
            return;
        }
        if (ready.isValid() && ready.isWritable()) {
            flush();
        }
        if (ready.isValid() && ready.isReadable()) {
            read();
        }
    }

    private void read() throws IOException {
        int n = channel.read(in);
        if (n < 0) {
            close("closed by peer");
            return;
        }
        if (n > 0) {
            lastReceived = System.nanoTime();
            deliver();
        }
    }

    private void deliver() {
        in.flip();
        while (!closed && in.remaining() >= Encapsulation.HEADER_OCTETS) {
            int length = in.getShort(in.position() + 2) & 0xFFFF;
            if (length > bounds.maxData()) {
                close(TOO_LONG);
                return;
            }
            int total = Encapsulation.HEADER_OCTETS + length;
            if (in.remaining() < total) {
                break;
            }
            byte[] one = new byte[total];
            in.get(one);
            stopPartialTimer();
            try {
                listener.message(Encapsulation.decode(one));
            } catch (MalformedMessageException e) {
                close("malformed message");
            }
        }
        if (closed) {
            return;
        }
        compact();
    }

    /** Keeps the started message and sizes the buffer for it. */
    private void compact() {
        int left = in.remaining();
        int announced = left >= 4 ? in.getShort(in.position() + 2) & 0xFFFF : 0;
        if (announced > bounds.maxData()) {
            // The length field is complete: refuse the message before a buffer of that size exists.
            close(TOO_LONG);
            return;
        }
        int needed = left >= 4 ? Encapsulation.HEADER_OCTETS + announced : 0;
        int size = Math.max(INITIAL_BUFFER, Math.max(needed, left));
        if (size > in.capacity() || (in.capacity() > INITIAL_BUFFER && size == INITIAL_BUFFER)) {
            byte[] rest = Arrays.copyOfRange(in.array(), in.position(), in.limit());
            in = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).put(rest);
        } else {
            in.compact();
        }
        if (left == 0) {
            stopPartialTimer();
        } else if (partialTimer == null) {
            partialTimer = loop.schedule(bounds.partialTimeout(), () -> close(NOT_COMPLETED));
        }
    }

    private void stopPartialTimer() {
        if (partialTimer != null) {
            partialTimer.cancel();
            partialTimer = null;
        }
    }

    @Override
    public void abort(String reason) {
        close(reason);
    }

    /**
     * Closes the connection, drops the queued messages and calls {@link Listener#closed(String)}. A second call does
     * nothing.
     *
     * @param reason why the connection closes, for diagnostics
     */
    public void close(String reason) {
        if (closed) {
            return;
        }
        closed = true;
        stopPartialTimer();
        pending.clear();
        try {
            channel.close();
        } catch (IOException e) {
            // Closing: nothing to do with the error.
            pendingOctets = 0;
        }
        listener.closed(reason);
    }
}
