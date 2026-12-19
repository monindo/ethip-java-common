package com.monindo.protocol.ethip.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.CipPath;
import com.monindo.protocol.ethip.CipStatus;
import com.monindo.protocol.ethip.DeviceIdentity;
import com.monindo.protocol.ethip.codec.ConnectionManager;
import com.monindo.protocol.ethip.codec.Cpf;
import com.monindo.protocol.ethip.codec.EPath;
import com.monindo.protocol.ethip.codec.Encapsulation;
import com.monindo.protocol.ethip.codec.IdentityItem;
import com.monindo.protocol.ethip.codec.IoDatagram;
import com.monindo.protocol.ethip.codec.MessageRouter;
import com.monindo.protocol.ethip.codec.MultipleService;
import com.monindo.protocol.ethip.codec.Octets;
import com.monindo.protocol.ethip.codec.TagCodec;
import com.monindo.protocol.ethip.diagnostics.DiagnosticEvent.Type;
import com.monindo.protocol.ethip.kb.Requirement;
import com.monindo.protocol.ethip.support.AnomalyReports.Stage;
import com.monindo.protocol.ethip.support.MessageRedaction.Layer;
import com.monindo.protocol.ethip.support.MessageRedaction.Redaction;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Where a report says that decoding stopped, and how each kind of message is redacted. */
@Tag("SEC-ERR-002")
class AnomalyStageTest {

    private static final CipPath IDENTITY_PATH = new CipPath(List.of(
            new CipPath.Logical(CipPath.LogicalType.CLASS, 1), new CipPath.Logical(CipPath.LogicalType.INSTANCE, 1)));

    private static byte[] encapsulation(int command, CipData data) {
        return Encapsulation.request(command, 1, 1, data).encode();
    }

    private static byte[] rr(CipData messageRouter) {
        return encapsulation(Encapsulation.SEND_RR_DATA, Cpf.unconnected(0, messageRouter));
    }

    private static byte[] unit(CipData messageRouter) {
        return encapsulation(Encapsulation.SEND_UNIT_DATA, Cpf.connected(5, 1, messageRouter));
    }

    private static Stage stage(String role, byte[] octets) {
        return AnomalyReports.stage(role, Type.SECURITY_MALFORMED, Layer.ENCAPSULATION, octets);
    }

    private static List<Redaction> redactions(byte[] octets, Layer layer) {
        return MessageRedaction.redact(octets, octets.length, layer, new MessageRedaction.Pseudonyms()).redactions();
    }

    @Test
    @Requirement("SEC-ERR-002")
    void everyStageOfAnEncapsulationMessageIsNamed() throws Exception {
        assertThat(stage("client", new byte[] {0x6F})).isEqualTo(new Stage("encapsulation", null, null, null));
        assertThat(stage("client", new byte[] {0x6F, 0, 9})).isEqualTo(
                new Stage("encapsulation", "send-rr-data", null, null));
        assertThat(stage("client", encapsulation(Encapsulation.SEND_RR_DATA, CipData.of(new byte[] {1, 0, 0, 0}))))
                .isEqualTo(new Stage("cpf", "send-rr-data", null, null));
        CipData reply = MessageRouter.reply(new MessageRouter.Reply(0x0E, CipStatus.SUCCESS, CipData.empty()));
        assertThat(stage("client", rr(reply))).isEqualTo(
                new Stage("service", "send-rr-data", "reply", "get-attribute-single"));
        assertThat(stage("client", unit(CipData.of(new byte[] {(byte) 0x8E, 0, 0})))).isEqualTo(
                new Stage("cip", "send-unit-data", "reply", "get-attribute-single"));
        assertThat(stage("client", rr(CipData.empty()))).isEqualTo(new Stage("cip", "send-rr-data", null, null));
        CipData request = MessageRouter.request(0x0E, IDENTITY_PATH, CipData.empty());
        assertThat(stage("client", rr(request))).isEqualTo(
                new Stage("cip", "send-rr-data", "request", "get-attribute-single"));
        assertThat(stage("server", rr(request))).isEqualTo(
                new Stage("service", "send-rr-data", "request", "get-attribute-single"));
        assertThat(stage("server", rr(reply))).isEqualTo(
                new Stage("cip", "send-rr-data", "reply", "get-attribute-single"));
        assertThat(stage("server", rr(CipData.of(new byte[] {0x4E, 5, 0x20})))).isEqualTo(
                new Stage("cip", "send-rr-data", "request", "service-4e"));
        assertThat(stage("server", unit(CipData.of(new byte[] {0x52, 1, (byte) 0xE0, 0})))).isEqualTo(
                new Stage("path", "send-unit-data", "request", "service-52"));
        CipData close = MessageRouter.request(ConnectionManager.FORWARD_CLOSE, ConnectionManager.PATH,
                CipData.empty());
        assertThat(stage("server", rr(close)).service()).isEqualTo("forward-close");
        CipData rmw = MessageRouter.request(0x4E, new CipPath(List.of(new CipPath.Symbol("T"))), CipData.empty());
        assertThat(stage("server", rr(rmw)).service()).isEqualTo("read-modify-write-tag");

        InetSocketAddress device = new InetSocketAddress(InetAddress.getByName("10.0.0.5"), 44818);
        DeviceIdentity identity = new DeviceIdentity(1, 2, 3, 4, 5, 0, 6, "Device", 3);
        byte[] list = encapsulation(Encapsulation.LIST_IDENTITY,
                Cpf.encode(List.of(new Cpf.Item(Cpf.LIST_IDENTITY, IdentityItem.encode(device, identity)))));
        assertThat(stage("client", list)).isEqualTo(new Stage("service", "list-identity", null, null));
        assertThat(AnomalyReports.stage("client", Type.SECURITY_UNMATCHED, Layer.ENCAPSULATION, list).stage())
                .isEqualTo("transaction");
        assertThat(stage("server", list).stage()).isEqualTo("encapsulation");
        assertThat(stage("client", encapsulation(Encapsulation.LIST_IDENTITY, Cpf.encode(List.of()))).stage())
                .isEqualTo("cpf");
        assertThat(stage("client", encapsulation(Encapsulation.REGISTER_SESSION, CipData.of(new byte[4]))))
                .isEqualTo(new Stage("encapsulation", "register-session", null, null));
    }

    @Test
    @Requirement("SEC-ERR-002")
    void theOtherLayersHaveTheirStages() {
        byte[] datagram = new IoDatagram(1, 1, 1, CipData.of(new byte[2])).encode();
        assertThat(AnomalyReports.stage("server", Type.SECURITY_MALFORMED, Layer.IO, datagram).stage())
                .isEqualTo("io");
        assertThat(AnomalyReports.stage("server", Type.SECURITY_UNMATCHED, Layer.IO, datagram).stage())
                .isEqualTo("transaction");
        assertThat(AnomalyReports.stage("server", Type.SECURITY_MALFORMED, Layer.IO, new byte[] {1}).stage())
                .isEqualTo("cpf");
        CipData reply = MessageRouter.reply(new MessageRouter.Reply(TagCodec.READ, CipStatus.SUCCESS,
                CipData.of(new byte[] {(byte) 0xC4, 0})));
        assertThat(AnomalyReports.stage("client", Type.SECURITY_MALFORMED, Layer.CIP, reply.bytes()))
                .isEqualTo(new Stage("service", null, "reply", "read-tag"));
    }

    @Test
    @Requirement("SEC-ERR-002")
    void everyCommandAndServiceHasAName() {
        int[] commands = {0x00, 0x04, 0x63, 0x64, 0x65, 0x66, 0x6F, 0x70, 0x99};
        assertThat(java.util.Arrays.stream(commands).mapToObj(AnomalyReports::commandName)).containsExactly("nop",
                "list-services", "list-identity", "list-interfaces", "register-session", "unregister-session",
                "send-rr-data", "send-unit-data", "command-0099");
        int[] services = {0x01, 0x02, 0x03, 0x04, 0x05, 0x0A, 0x0E, 0x10, 0x4B, 0x4C, 0x4D, 0x53, 0x54, 0x55, 0x5B,
            0x7F};
        assertThat(java.util.Arrays.stream(services).mapToObj(s -> AnomalyReports.serviceName(s, 1))).containsExactly(
                "get-attributes-all", "set-attributes-all", "get-attribute-list", "set-attribute-list", "reset",
                "multiple-service-packet", "get-attribute-single", "set-attribute-single", "execute-pccc",
                "read-tag", "write-tag", "write-tag-fragmented", "forward-open", "get-instance-attribute-list",
                "large-forward-open", "service-7f");
        assertThat(AnomalyReports.serviceName(0x4E, 6)).isEqualTo("forward-close");
        assertThat(AnomalyReports.serviceName(0x4E, 0x6B)).isEqualTo("read-modify-write-tag");
        assertThat(AnomalyReports.serviceName(0x52, 6)).isEqualTo("unconnected-send");
        assertThat(AnomalyReports.serviceName(0x52, 0x6B)).isEqualTo("read-tag-fragmented");
        assertThat(AnomalyReports.serviceName(0x52, -1)).isEqualTo("service-52");
    }

    @Test
    @Requirement("SEC-ERR-002")
    void pathSegmentsOfEveryKindAreWalked() {
        CipData path = CipData.of(EPath.encode(new CipPath(List.of(
                new CipPath.Port(18, CipData.of("10.9.8.7".getBytes(StandardCharsets.US_ASCII))),
                new CipPath.ElectronicKey(1, 2, 3, 4, 5, true),
                new CipPath.Logical(CipPath.LogicalType.CLASS, 0x1234),
                new CipPath.Logical(CipPath.LogicalType.INSTANCE, 0x12345678L),
                new CipPath.Data(CipData.of("ab".getBytes(StandardCharsets.US_ASCII)))))));
        byte[] message = new Octets.Writer().u8(0x0E).u8(path.length() / 2).data(path).toData().bytes();
        List<Redaction> r = redactions(message, Layer.CIP);
        assertThat(r).extracting(Redaction::why).containsExactly("address", "service-data");
        // A symbolic segment, an unknown data segment, a network segment and a reserved logical format stop the walk.
        assertThat(redactions(new byte[] {0x0E, 3, 0x63, 'a', 'b', 'c', 0x20, 1}, Layer.CIP))
                .extracting(Redaction::why).containsExactly("symbol");
        assertThat(redactions(new byte[] {0x0E, 2, 0x60, 1, 2, 3}, Layer.CIP)).extracting(Redaction::why)
                .containsExactly("service-data");
        assertThat(redactions(new byte[] {0x0E, 2, (byte) 0x98, 1, 2, 3}, Layer.CIP)).hasSize(1);
        assertThat(redactions(new byte[] {0x0E, 2, 0x43, 1, 2, 3}, Layer.CIP)).hasSize(1);
        assertThat(redactions(new byte[] {0x0E, 2, 0x23, 1, 2, 3}, Layer.CIP)).hasSize(1);
    }

    @Test
    @Requirement("SEC-ERR-002")
    void repliesOfEachServiceKeepTheirNumbersOnly() {
        CipData opened = ConnectionManager.encode(new ConnectionManager.Opened(1, 2,
                new ConnectionManager.Triad(3, 4, 5), 6, 7));
        CipData withApplication = new Octets.Writer().data(CipData.of(java.util.Arrays.copyOf(opened.bytes(), 24)))
                .u8(1).u8(0).u16(0xBEEF).toData();
        assertThat(redactions(reply(ConnectionManager.FORWARD_OPEN, CipStatus.SUCCESS, withApplication), Layer.CIP))
                .containsExactly(new Redaction(30, 2, "service-data"));
        assertThat(redactions(reply(ConnectionManager.FORWARD_OPEN, CipStatus.of(1, 0x100),
                ConnectionManager.failure(new ConnectionManager.Triad(3, 4, 5))), Layer.CIP)).isEmpty();
        assertThat(redactions(reply(ConnectionManager.FORWARD_CLOSE, CipStatus.SUCCESS,
                ConnectionManager.forwardCloseReply(new ConnectionManager.Triad(3, 4, 5))), Layer.CIP)).isEmpty();
        assertThat(redactions(reply(0x52, CipStatus.of(1, 0x0204), CipData.of(new byte[] {2, 0})), Layer.CIP))
                .isEmpty();
        assertThat(redactions(reply(0x52, CipStatus.of(6), new Octets.Writer().u16(0xC3).u16(7).toData()),
                Layer.CIP)).isEmpty();
        assertThat(redactions(reply(0x03, CipStatus.SUCCESS, new Octets.Writer().u16(1).u16(1).u16(0).u16(9)
                .toData()), Layer.CIP)).containsExactly(new Redaction(6, 6, "service-data"));
        CipData pccc = new Octets.Writer().u8(7).u16(1).u32(2).u8(0x4F).u8(0xF0).u16(9).u8(0x10).u16(0xABCD)
                .toData();
        assertThat(redactions(reply(0x4B, CipStatus.SUCCESS, pccc), Layer.CIP))
                .containsExactly(new Redaction(16, 2, "service-data"));
        CipData packet = MultipleService.encode(List.of(
                MessageRouter.reply(new MessageRouter.Reply(0x0E, CipStatus.SUCCESS, CipData.of(new byte[] {7}))),
                MessageRouter.reply(new MessageRouter.Reply(TagCodec.READ, CipStatus.SUCCESS,
                        new Octets.Writer().u16(0xC4).u32(1).toData()))));
        assertThat(redactions(reply(MultipleService.SERVICE, CipStatus.SUCCESS, packet), Layer.CIP))
                .extracting(Redaction::length).containsExactly(1);
        assertThat(redactions(reply(MultipleService.SERVICE, CipStatus.SUCCESS,
                new Octets.Writer().u16(2).u16(1).u16(0).u16(0xFFFF).toData()), Layer.CIP)).hasSize(1);
        assertThat(redactions(reply(MultipleService.SERVICE, CipStatus.SUCCESS,
                new Octets.Writer().u16(300).toData()), Layer.CIP)).isEmpty();
    }

    @Test
    @Requirement("SEC-ERR-002")
    void requestsOfEachServiceKeepTheirNumbersOnly() {
        CipData pccc = new Octets.Writer().u8(7).u16(1).u32(2).u8(0x0F).u8(0).u16(9).u8(0xA2).u16(0x1234)
                .toData();
        CipPath pcccPath = new CipPath(List.of(new CipPath.Logical(CipPath.LogicalType.CLASS, 0x67),
                new CipPath.Logical(CipPath.LogicalType.INSTANCE, 1)));
        assertThat(redactions(MessageRouter.request(0x4B, pcccPath, pccc).bytes(), Layer.CIP))
                .containsExactly(new Redaction(18, 2, "service-data"));
        CipPath tag = new CipPath(List.of(new CipPath.Symbol("AB")));
        CipData fragment = new Octets.Writer().u16(0xC4).u16(1).u32(0).u32(5).toData();
        assertThat(redactions(MessageRouter.request(TagCodec.WRITE_FRAGMENTED, tag, fragment).bytes(), Layer.CIP))
                .extracting(Redaction::why).containsExactly("symbol");
        CipData close = ConnectionManager.encodeForwardClose(new ConnectionManager.Triad(1, 2, 3),
                CipData.of(EPath.encode(new CipPath(List.of(new CipPath.Symbol("C"))))));
        assertThat(redactions(MessageRouter.request(ConnectionManager.FORWARD_CLOSE, ConnectionManager.PATH, close)
                .bytes(), Layer.CIP)).extracting(Redaction::why).containsExactly("symbol");
        CipData unknown = MessageRouter.request(0x33, IDENTITY_PATH, CipData.of(new byte[] {1, 2}));
        assertThat(redactions(unknown.bytes(), Layer.CIP)).containsExactly(new Redaction(6, 2, "service-data"));
        assertThat(redactions(MessageRouter.request(0x05, IDENTITY_PATH, CipData.of(new byte[] {1})).bytes(),
                Layer.CIP)).isEmpty();
        // A NOP carries arbitrary data; an unknown item and octets after the items are redacted.
        assertThat(redactions(encapsulation(Encapsulation.NOP, CipData.of(new byte[] {1, 2})), Layer.ENCAPSULATION))
                .containsExactly(new Redaction(24, 2, "service-data"));
        byte[] items = encapsulation(Encapsulation.LIST_SERVICES, new Octets.Writer().u16(1).u16(0x7777).u16(1)
                .u8(5).u8(9).toData());
        assertThat(redactions(items, Layer.ENCAPSULATION)).containsExactly(new Redaction(30, 2, "service-data"));
    }

    private static byte[] reply(int service, CipStatus status, CipData data) {
        return MessageRouter.reply(new MessageRouter.Reply(service, status, data)).bytes();
    }
}
