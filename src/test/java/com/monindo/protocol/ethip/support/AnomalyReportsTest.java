package com.monindo.protocol.ethip.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.CipStatus;
import com.monindo.protocol.ethip.DeviceIdentity;
import com.monindo.protocol.ethip.anomaly.AnomalyLog;
import com.monindo.protocol.ethip.anomaly.AnomalyReplay;
import com.monindo.protocol.ethip.anomaly.AnomalyReport;
import com.monindo.protocol.ethip.codec.Cpf;
import com.monindo.protocol.ethip.codec.Encapsulation;
import com.monindo.protocol.ethip.codec.IoDatagram;
import com.monindo.protocol.ethip.codec.MessageRouter;
import com.monindo.protocol.ethip.codec.Octets;
import com.monindo.protocol.ethip.codec.TagCodec;
import com.monindo.protocol.ethip.diagnostics.DiagnosticEvent;
import com.monindo.protocol.ethip.diagnostics.DiagnosticEvent.Type;
import com.monindo.protocol.ethip.kb.Requirement;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SEC-ERR-002")
class AnomalyReportsTest {

    private static final InetSocketAddress PEER = new InetSocketAddress(InetAddress.getLoopbackAddress(), 44818);

    private final List<String> lines = new ArrayList<>();
    private final AtomicLong clock = new AtomicLong(1_000_000_000L);

    private AnomalyReports reports(String role) {
        return new AnomalyReports(role, Runnable::run, lines::add, Map.of("acceptRepliesWithoutReplyBit", false),
                clock::get);
    }

    /** A SendRRData reply whose Message Router reply has no reply bit. */
    private static byte[] replyWithoutBit() {
        CipData mr = new Octets.Writer().u8(TagCodec.READ).u8(0).u8(0).u8(0).u16(0xC4).u32(5).toData();
        return Encapsulation.request(Encapsulation.SEND_RR_DATA, 1, 1, Cpf.unconnected(0, mr)).encode();
    }

    private static byte[] tooShort() {
        return Encapsulation.request(Encapsulation.SEND_RR_DATA, 1, 1, CipData.of(new byte[] {0, 0, 0, 0}))
                .encode();
    }

    /** Emits one event about the message, as a receive path does, and returns the delivered detail. */
    private static String receive(AnomalyReports a, byte[] octets, Type type, String detail) {
        String[] delivered = new String[1];
        a.receive(PEER, () -> octets, MessageRedaction.Layer.ENCAPSULATION, "tcp", true,
                () -> delivered[0] = a.reported(type, PEER.toString(), detail));
        return delivered[0];
    }

    /** A text without digits for each number: digits do not count in a signature. */
    private static String letters(int n) {
        StringBuilder sb = new StringBuilder();
        do {
            sb.append((char) ('a' + n % 26));
            n /= 26;
        } while (n > 0);
        return sb.toString();
    }

    /** An exception that started in code outside the library. */
    private static IllegalStateException fromApplication() {
        IllegalStateException e = new IllegalStateException("application");
        e.setStackTrace(new StackTraceElement[] {new StackTraceElement("com.example.App", "run", "App.java", 1)});
        return e;
    }

    private AnomalyReport only() {
        assertThat(lines).hasSize(1);
        return AnomalyLog.parse(lines.get(0));
    }

    @Test
    @Requirement("SEC-ERR-002")
    void aMalformedReplyGivesOneValidLineThatReplaysToTheSameStage() {
        AnomalyReports a = reports("client");
        a.library("ethip-client", AnomalyReports.class);
        String detail = receive(a, replyWithoutBit(), Type.SECURITY_MALFORMED, "reply without the reply bit refused");
        AnomalyReport r = only();
        assertThat(detail).isEqualTo("reply without the reply bit refused (report " + r.id() + ")");
        assertThat(r.role()).isEqualTo("client");
        assertThat(r.transport()).isEqualTo("tcp");
        assertThat(r.security()).isFalse();
        assertThat(r.event().stage()).isEqualTo("cip");
        assertThat(r.event().command()).contains("send-rr-data");
        assertThat(r.event().service()).contains("read-tag");
        assertThat(r.signature()).startsWith("cip/SECURITY_MALFORMED/read-tag/");
        assertThat(AnomalyReplay.replay(r)).isEqualTo(new AnomalyReplay.Outcome.Refused("cip",
                "reply without the reply bit refused"));
        String line = lines.get(0);
        assertThat(line).startsWith("EtherNet/IP anomaly report " + r.id() + " (SECURITY_MALFORMED). Please report"
                + " it: open https://github.com/monindo/ethip-java-client/issues/new?template=protocol-anomaly.yml");
        String title = URLDecoder.decode(line.substring(line.indexOf("title=") + 6, line.indexOf(' ',
                line.indexOf("title="))), StandardCharsets.UTF_8);
        assertThat(title).isEqualTo("Protocol anomaly " + r.signature());
        assertThat(line).doesNotContain("\n").matches("[\\x20-\\x7e]+");
        assertThat(line).contains("\"address\":\"192.0.2.10:44818\"").doesNotContain("127.0.0.1");
    }

    @Test
    @Requirement("SEC-ERR-002")
    void theSameAnomalyIsLoggedOnceThenAgainAfterAnHourWithItsCount() {
        AnomalyReports a = reports("client");
        String first = receive(a, tooShort(), Type.SECURITY_MALFORMED, "message too short");
        String second = receive(a, tooShort(), Type.SECURITY_MALFORMED, "message too short");
        assertThat(lines).hasSize(1);
        assertThat(second).isEqualTo(first);
        clock.addAndGet(TimeUnit.HOURS.toNanos(1));
        receive(a, tooShort(), Type.SECURITY_MALFORMED, "message too short");
        assertThat(lines).hasSize(2);
        assertThat(lines.get(1)).contains("\"occurrences\":3");
        assertThat(AnomalyLog.parse(lines.get(1)).signature()).isEqualTo(AnomalyLog.parse(lines.get(0)).signature());
    }

    @Test
    @Requirement("SEC-ERR-002")
    void reportsAreBoundedInAMinuteAndInSignatures() {
        AnomalyReports a = reports("server");
        for (int i = 0; i < 30; i++) {
            receive(a, tooShort(), Type.SECURITY_MALFORMED, "case " + letters(i));
        }
        assertThat(lines).hasSize(AnomalyReports.REPORTS_PER_MINUTE);
        for (int i = 0; i < AnomalyReports.MAX_SIGNATURES + 20; i++) {
            clock.addAndGet(TimeUnit.MINUTES.toNanos(1));
            receive(a, tooShort(), Type.SECURITY_MALFORMED, "kind " + letters(i));
        }
        assertThat(lines).hasSize(AnomalyReports.MAX_SIGNATURES);
    }

    @Test
    @Requirement("SEC-ERR-002")
    void onlyMalformedMessagesAndUnmatchedRepliesAreReportedOncePerMessage() {
        AnomalyReports a = reports("client");
        assertThat(a.reported(Type.SECURITY_MALFORMED, "", "outside a receive")).isEqualTo("outside a receive");
        assertThat(receive(a, tooShort(), Type.SECURITY_OVERLOAD, "full")).isEqualTo("full");
        assertThat(lines).isEmpty();
        a.receive(PEER, AnomalyReportsTest::tooShort, MessageRedaction.Layer.ENCAPSULATION, "tcp", false, () -> {
            assertThat(a.reported(Type.SECURITY_UNMATCHED, "", "not for us")).isEqualTo("not for us");
        });
        assertThat(lines).isEmpty();
        a.receive(PEER, AnomalyReportsTest::tooShort, MessageRedaction.Layer.ENCAPSULATION, "tcp", true, () -> {
            assertThat(a.reported(Type.SECURITY_MALFORMED, "", "first")).contains("(report ");
            assertThat(a.reported(Type.SECURITY_MALFORMED, "", "second")).isEqualTo("second");
        });
        assertThat(lines).hasSize(1);
    }

    @Test
    @Requirement("SEC-ERR-002")
    void anUnmatchedReplyThatDecodesIsATransactionAnomaly() {
        AnomalyReports a = reports("client");
        CipData mr = MessageRouter.reply(new MessageRouter.Reply(0x0E, CipStatus.SUCCESS, CipData.of(new byte[] {1})));
        byte[] reply = Encapsulation.request(Encapsulation.SEND_RR_DATA, 1, 99, Cpf.unconnected(0, mr)).encode();
        receive(a, reply, Type.SECURITY_UNMATCHED, "reply matches no request");
        AnomalyReport r = only();
        assertThat(r.event().stage()).isEqualTo("transaction");
        assertThat(r.event().service()).contains("get-attribute-single");
    }

    @Test
    @Requirement("SEC-ERR-002")
    void anExceptionFromTheLibraryAsksForPrivateDisclosure() {
        AnomalyReports a = reports("server");
        assertThatThrownBy(() -> a.receive(PEER, AnomalyReportsTest::tooShort, MessageRedaction.Layer.ENCAPSULATION,
                "tcp", false, () -> CipData.of(null)))
                .isInstanceOf(RuntimeException.class);
        AnomalyReport r = only();
        assertThat(r.security()).isTrue();
        assertThat(r.event().type()).isEqualTo("HANDLER_ERROR");
        assertThat(r.event().site()).isPresent();
        assertThat(lines.get(0)).contains("possible security issue in the library. Do not open a public issue")
                .contains("https://github.com/monindo/ethip-java-server/security/policy")
                .doesNotContain("issues/new");
    }

    @Test
    @Requirement("SEC-ERR-002")
    void anExceptionFromTheApplicationGivesNoReport() {
        AnomalyReports a = reports("server");
        Runnable application = () -> {
            throw fromApplication();
        };
        assertThatThrownBy(() -> a.receive(PEER, AnomalyReportsTest::tooShort, MessageRedaction.Layer.ENCAPSULATION,
                "tcp", false, application)).hasMessage("application");
        assertThat(AnomalyReports.fromLibrary(fromApplication())).isFalse();
        assertThat(lines).isEmpty();
    }

    @Test
    @Requirement("SEC-ERR-002")
    void thePeerIdentityIsInTheReport() {
        AnomalyReports a = reports("client");
        a.identities(peer -> AnomalyReports.PeerIdentity.of(new DeviceIdentity(1, 0x0E, 166, 33, 11, 0, 5,
                "1756-L83E/B\u0007", 3)));
        receive(a, tooShort(), Type.SECURITY_MALFORMED, "message too short");
        assertThat(lines.get(0)).contains("\"vendorId\":1,\"deviceType\":14,\"productCode\":166,\"revision\":\"33.11\","
                + "\"productName\":\"1756-L83E/B?\"");
        only();
    }

    @Test
    @Requirement("SEC-ERR-002")
    void aMessageAboveTheBoundGivesNoReport() {
        AnomalyReports a = reports("client");
        byte[] big = new byte[AnomalyReports.MAX_FRAME_OCTETS + 1];
        assertThat(receive(a, big, Type.SECURITY_MALFORMED, "too long")).isEqualTo("too long");
        assertThat(lines).isEmpty();
    }

    @Test
    @Requirement("SEC-ERR-002")
    void aReplyDecodedLaterIsReportedAlone() {
        AnomalyReports a = reports("client");
        CipData reply = MessageRouter.reply(new MessageRouter.Reply(TagCodec.READ, CipStatus.SUCCESS,
                new Octets.Writer().u16(0x99).u32(1).toData()));
        String detail = a.reportMessage(PEER, "tcp", reply.bytes(), "unsupported data type 153");
        AnomalyReport r = only();
        assertThat(detail).endsWith("(report " + r.id() + ")");
        assertThat(r.frameAtFault().layer()).isEqualTo("cip");
        assertThat(r.event().stage()).isEqualTo("service");
        assertThat(r.event().cip()).contains("reply");
        assertThat(AnomalyReplay.replay(r)).isInstanceOf(AnomalyReplay.Outcome.Refused.class);
    }

    @Test
    @Requirement("SEC-ERR-002")
    void aClassOneDatagramIsReportedWithoutItsData() {
        AnomalyReports a = reports("server");
        byte[] datagram = new IoDatagram(7, 1, 1, CipData.of(new byte[] {9, 9, 9})).encode();
        a.receive(PEER, () -> datagram, MessageRedaction.Layer.IO, "udp", false,
                () -> a.reported(Type.SECURITY_MALFORMED, "", "I/O data size"));
        AnomalyReport r = only();
        assertThat(r.event().stage()).isEqualTo("io");
        assertThat(r.frameAtFault().octets()).endsWith(0, 0, 0);
        assertThat(AnomalyReplay.replay(r)).isEqualTo(new AnomalyReplay.Outcome.Decoded("io"));
    }

    @Test
    @Requirement("SEC-ERR-002")
    void diagnosticsDeliverTheReportIdAndTheSystemLoggerGetsTheLine() throws Exception {
        List<DiagnosticEvent> events = new ArrayList<>();
        Diagnostics d = new Diagnostics(events::add, Runnable::run);
        AnomalyReports a = new AnomalyReports("server", Runnable::run, AnomalyReports.systemLogger(), Map.of(),
                System::nanoTime);
        d.reporter(a::reported);
        byte[] message = Encapsulation.request(Encapsulation.SEND_RR_DATA, 1, 1,
                Cpf.unconnected(0, CipData.of(new byte[] {(byte) 0xCC, 9}))).encode();
        try (AnomalyLog log = AnomalyLog.capture()) {
            a.receive(PEER, () -> message, MessageRedaction.Layer.ENCAPSULATION, "tcp", false,
                    () -> d.emit(Type.SECURITY_MALFORMED, PEER.toString(), "request with the reply bit set"));
            AnomalyReport r = log.report(0);
            assertThat(events).singleElement().satisfies(e -> assertThat(e.detail())
                    .isEqualTo("request with the reply bit set (report " + r.id() + ")"));
            assertThat(r.role()).isEqualTo("server");
            assertThat(r.event().stage()).isEqualTo("cip");
            assertThat(AnomalyReplay.replay(r)).isEqualTo(new AnomalyReplay.Outcome.Refused("cip",
                    "request with the reply bit set"));
        }
    }
}
