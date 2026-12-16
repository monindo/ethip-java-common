package com.monindo.protocol.ethip.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.codec.Encapsulation;
import com.monindo.protocol.ethip.support.Diagnostics;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import com.monindo.protocol.ethip.kb.Requirement;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Framing and bounds against a plain socket on the loopback. */
@Tag("SEC-RES-001")
class TransportTest {

    private static final class Sink implements FramedTcp.Listener {
        final LinkedBlockingQueue<Encapsulation> messages = new LinkedBlockingQueue<>();
        final CompletableFuture<Void> connected = new CompletableFuture<>();
        final CompletableFuture<String> closed = new CompletableFuture<>();

        @Override
        public void connected() {
            connected.complete(null);
        }

        @Override
        public void message(Encapsulation message) {
            messages.add(message);
        }

        @Override
        public void closed(String reason) {
            closed.complete(reason);
        }
    }

    private static final FramedTcp.Bounds BOUNDS = new FramedTcp.Bounds(2_000, 5_000, Duration.ofMillis(200));

    private static EventLoop loop() {
        return EventLoop.start("test", new Diagnostics(e -> {
        }, Runnable::run));
    }

    private static FramedTcp connect(EventLoop loop, int port, Sink sink) {
        CompletableFuture<FramedTcp> f = new CompletableFuture<>();
        loop.execute(() -> {
            try {
                f.complete(FramedTcp.connect(loop,
                        new InetSocketAddress(InetAddress.getLoopbackAddress(), port), BOUNDS, sink));
            } catch (IOException e) {
                f.completeExceptionally(e);
            }
        });
        return f.join();
    }

    private static <T> T get(CompletableFuture<T> f) throws Exception {
        return f.get(5, TimeUnit.SECONDS);
    }

    @Test
    @Requirement({"REQ-ENCAP-004", "SEC-PKT-001"})
    void messagesAreDelimitedByTheLengthField() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
                EventLoop loop = loop()) {
            Sink sink = new Sink();
            connect(loop, server.getLocalPort(), sink);
            try (Socket peer = server.accept()) {
                get(sink.connected);
                byte[] one = Encapsulation.request(1, 0, 7, CipData.of(new byte[1_500])).encode();
                byte[] two = Encapsulation.request(2, 0, 8, CipData.empty()).encode();
                byte[] both = java.util.Arrays.copyOf(one, one.length + two.length);
                System.arraycopy(two, 0, both, one.length, two.length);
                for (int from = 0; from < both.length; from += 700) {
                    peer.getOutputStream().write(both, from, Math.min(700, both.length - from));
                    peer.getOutputStream().flush();
                }
                assertThat(sink.messages.poll(5, TimeUnit.SECONDS).data().length()).isEqualTo(1_500);
                assertThat(sink.messages.poll(5, TimeUnit.SECONDS).command()).isEqualTo(2);
                // A started message that does not end closes the connection.
                peer.getOutputStream().write(one, 0, 40);
                assertThat(get(sink.closed)).isEqualTo("message not completed in time");
            }
        }
    }

    @Test
    @Requirement({"SEC-PKT-001", "SEC-RES-001"})
    void tooLongMessagesAndFullQueuesClose() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 2, InetAddress.getLoopbackAddress());
                EventLoop loop = loop()) {
            Sink sink = new Sink();
            connect(loop, server.getLocalPort(), sink);
            try (Socket peer = server.accept()) {
                peer.getOutputStream().write(Encapsulation.request(1, 0, 0, CipData.of(new byte[3_000])).encode());
                assertThat(get(sink.closed)).isEqualTo("message longer than the limit");
            }
            Sink second = new Sink();
            FramedTcp tcp = connect(loop, server.getLocalPort(), second);
            try (Socket peer = server.accept()) {
                get(second.connected);
                loop.execute(() -> tcp.send(Encapsulation.request(1, 0, 0, CipData.of(new byte[6_000]))));
                assertThat(get(second.closed)).isEqualTo("send queue full");
                assertThat(peer.getInputStream().read()).isEqualTo(-1);
            }
        }
    }

    @Test
    void acceptedChannelsResetsAndRefusedConnects() throws Exception {
        try (java.nio.channels.ServerSocketChannel server = java.nio.channels.ServerSocketChannel.open();
                EventLoop loop = loop()) {
            server.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
            int port = ((InetSocketAddress) server.getLocalAddress()).getPort();
            Sink accepted = new Sink();
            Sink sink = new Sink();
            FramedTcp client = connect(loop, port, sink);
            java.nio.channels.SocketChannel channel = server.accept();
            CompletableFuture<FramedTcp> other = new CompletableFuture<>();
            loop.execute(() -> {
                try {
                    other.complete(FramedTcp.accepted(loop, channel, BOUNDS, accepted));
                } catch (IOException e) {
                    other.completeExceptionally(e);
                }
            });
            get(other);
            get(sink.connected);
            // Larger than a socket buffer, so that the write continues on the writable event.
            loop.execute(() -> {
                for (int i = 0; i < 2; i++) {
                    client.send(Encapsulation.request(i, 0, 0, CipData.of(new byte[1_900])));
                }
            });
            assertThat(accepted.messages.poll(5, TimeUnit.SECONDS)).isNotNull();
            assertThat(client.lastReceivedNanos()).isNotZero();
            assertThat(client.isClosed()).isFalse();
            loop.execute(() -> client.close("done"));
            assertThat(get(sink.closed)).isEqualTo("done");
            assertThat(get(accepted.closed)).isEqualTo("closed by peer");
            server.close();
            Sink refused = new Sink();
            connect(loop, port, refused);
            assertThat(get(refused.closed)).startsWith("I/O error");
        }
    }

    @Test
    @Requirement("SEC-LIFE-001")
    void datagramsAndTimersAndClose() throws Exception {
        EventLoop loop = loop();
        LinkedBlockingQueue<byte[]> received = new LinkedBlockingQueue<>();
        CompletableFuture<UdpSocket> opened = new CompletableFuture<>();
        CompletableFuture<Void> timer = new CompletableFuture<>();
        loop.execute(() -> {
            try {
                UdpSocket s = UdpSocket.open(loop, new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), true,
                        (from, octets) -> received.add(octets));
                s.send(new byte[] {1, 2}, s.localAddress());
                opened.complete(s);
                loop.schedule(Duration.ofMillis(10), () -> {
                    throw new IllegalStateException("isolated");
                });
                loop.schedule(Duration.ofMillis(20), () -> timer.complete(null));
            } catch (IOException e) {
                opened.completeExceptionally(e);
            }
        });
        get(opened);
        assertThat(received.poll(5, TimeUnit.SECONDS)).containsExactly(1, 2);
        get(timer);
        loop.close();
        assertThatThrownBy(() -> loop.execute(() -> {
        })).isInstanceOf(RejectedExecutionException.class);
    }
}
