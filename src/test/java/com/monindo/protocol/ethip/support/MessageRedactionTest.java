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
import com.monindo.protocol.ethip.codec.SockaddrInfo;
import com.monindo.protocol.ethip.codec.TagCodec;
import com.monindo.protocol.ethip.kb.Requirement;
import com.monindo.protocol.ethip.support.MessageRedaction.Layer;
import com.monindo.protocol.ethip.support.MessageRedaction.Redacted;
import com.monindo.protocol.ethip.support.MessageRedaction.Redaction;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SEC-ERR-002")
class MessageRedactionTest {

    private static final DeviceIdentity IDENTITY = new DeviceIdentity(1, 0x0C, 65, 2, 3, 0, 0x01020304L,
            "Test Adapter", 3);

    private static Redacted redact(byte[] octets, Layer layer) {
        return MessageRedaction.redact(octets, octets.length, layer, new MessageRedaction.Pseudonyms());
    }

    private static byte[] rr(CipData messageRouter) {
        return Encapsulation.request(Encapsulation.SEND_RR_DATA, 0x11223344L, 7,
                Cpf.unconnected(10, messageRouter)).encode();
    }

    private static int find(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    @Test
    @Requirement("SEC-ERR-002")
    void theAddressOfAnIdentityBecomesADocumentationAddressAndTheProductStays() throws Exception {
        InetSocketAddress device = new InetSocketAddress(InetAddress.getByName("10.20.30.40"), 44818);
        byte[] reply = Encapsulation.request(Encapsulation.LIST_IDENTITY, 0, 1,
                Cpf.encode(List.of(new Cpf.Item(Cpf.LIST_IDENTITY, IdentityItem.encode(device, IDENTITY)))))
                .encode();
        Redacted r = redact(reply, Layer.ENCAPSULATION);
        byte[] out = r.octets();
        assertThat(find(out, new byte[] {10, 20, 30, 40})).isEqualTo(-1);
        int at = find(out, new byte[] {(byte) 192, 0, 2, 10});
        assertThat(r.redactions()).containsExactly(new Redaction(at, 4, "address"));
        assertThat(new String(out, StandardCharsets.ISO_8859_1)).contains("Test Adapter");
        IdentityItem.Decoded decoded = IdentityItem.decode(Cpf.decode(Octets.Reader.of(
                Encapsulation.decode(out).data())).get(0).data());
        assertThat(decoded.identity()).isEqualTo(IDENTITY);
        assertThat(decoded.address().getPort()).isEqualTo(44818);
    }

    @Test
    @Requirement("SEC-ERR-002")
    void theSameAddressGetsTheSameReplacementAndSpecialAddressesStay() throws Exception {
        MessageRedaction.Pseudonyms p = new MessageRedaction.Pseudonyms();
        InetSocketAddress peer = new InetSocketAddress(InetAddress.getByName("10.20.30.40"), 2222);
        assertThat(p.address(peer)).isEqualTo("192.0.2.10:2222");
        CipData items = Cpf.encode(List.of(
                new Cpf.Item(Cpf.SOCKADDR_O_T, SockaddrInfo.encode(new InetSocketAddress(
                        InetAddress.getByName("239.192.1.0"), 2222))),
                new Cpf.Item(Cpf.SOCKADDR_T_O, SockaddrInfo.encode(peer)),
                new Cpf.Item(Cpf.SOCKADDR_T_O, SockaddrInfo.encode(new InetSocketAddress(
                        InetAddress.getByName("0.0.0.0"), 2222)))));
        byte[] message = Encapsulation.request(Encapsulation.SEND_RR_DATA, 1, 1,
                new Octets.Writer().u32(0).u16(0).data(items).toData()).encode();
        byte[] out = MessageRedaction.redact(message, message.length, Layer.ENCAPSULATION, p).octets();
        assertThat(find(out, new byte[] {(byte) 239, (byte) 192, 1, 0})).isPositive();
        assertThat(find(out, new byte[] {(byte) 192, 0, 2, 10})).isPositive();
        assertThat(find(out, new byte[] {10, 20, 30, 40})).isEqualTo(-1);
    }

    @Test
    @Requirement("SEC-ERR-002")
    void tagNamesAreReplacedAndKeepTheirLengthAndTheProgramPrefix() {
        CipPath path = new CipPath(List.of(new CipPath.Symbol("Program:Line3"), new CipPath.Symbol("Pump_Speed")));
        byte[] message = rr(MessageRouter.request(TagCodec.READ, path, new Octets.Writer().u16(1).toData()));
        Redacted r = redact(message, Layer.ENCAPSULATION);
        String text = new String(r.octets(), StandardCharsets.ISO_8859_1);
        assertThat(text).contains("Program:xxxxx").contains("xxxxxxxxxx").doesNotContain("Line3")
                .doesNotContain("Pump");
        assertThat(r.redactions()).extracting(Redaction::why).containsOnly("symbol");
        assertThat(r.octets()).hasSameSizeAs(message);
        CipData redacted = Cpf.unconnectedData(Cpf.parseMessage(Encapsulation.decode(r.octets()).data()));
        assertThat(EPath.decode(MessageRouter.parseRequest(redacted).path().bytes()).segments()).hasSize(2);
    }

    @Test
    @Requirement("SEC-ERR-002")
    void elementaryValuesStayAndStructureValuesAreBlanked() {
        CipPath tag = new CipPath(List.of(new CipPath.Symbol("Counter")));
        CipData dint = new Octets.Writer().u16(0xC4).u16(1).u32(0x01020304L).toData();
        byte[] write = rr(MessageRouter.request(TagCodec.WRITE, tag, dint));
        assertThat(find(redact(write, Layer.ENCAPSULATION).octets(), new byte[] {4, 3, 2, 1})).isPositive();

        CipData structure = new Octets.Writer().u16(TagCodec.STRUCTURE).u16(0x0FCE).u16(1)
                .bytes("SECRET".getBytes(StandardCharsets.US_ASCII)).toData();
        Redacted r = redact(rr(MessageRouter.request(TagCodec.WRITE, tag, structure)), Layer.ENCAPSULATION);
        assertThat(new String(r.octets(), StandardCharsets.US_ASCII)).doesNotContain("SECRET");
        assertThat(r.redactions()).extracting(Redaction::why).contains("service-data");

        CipData read = MessageRouter.reply(new MessageRouter.Reply(TagCodec.READ, CipStatus.SUCCESS,
                new Octets.Writer().u16(0xDA).u8(6).bytes("SECRET".getBytes(StandardCharsets.US_ASCII)).toData()));
        assertThat(new String(redact(read.bytes(), Layer.CIP).octets(), StandardCharsets.US_ASCII))
                .doesNotContain("SECRET");
    }

    @Test
    @Requirement("SEC-ERR-002")
    void attributeValuesAndUnknownDataAreBlanked() {
        CipData reply = MessageRouter.reply(new MessageRouter.Reply(0x0E, CipStatus.SUCCESS,
                CipData.of("plant-7.example".getBytes(StandardCharsets.US_ASCII))));
        Redacted r = redact(reply.bytes(), Layer.CIP);
        assertThat(r.redactions()).containsExactly(new Redaction(4, 15, "service-data"));
        CipData set = MessageRouter.request(0x10, new CipPath(List.of(
                new CipPath.Logical(CipPath.LogicalType.CLASS, 0xF5),
                new CipPath.Logical(CipPath.LogicalType.INSTANCE, 1),
                new CipPath.Logical(CipPath.LogicalType.ATTRIBUTE, 6))),
                CipData.of("plant-7.example".getBytes(StandardCharsets.US_ASCII)));
        assertThat(new String(redact(set.bytes(), Layer.CIP).octets(), StandardCharsets.US_ASCII))
                .doesNotContain("plant");
    }

    @Test
    @Requirement("SEC-ERR-002")
    void theProcessDataOfAClassOneDatagramIsBlanked() {
        byte[] datagram = new IoDatagram(0x1234, 9, 9, CipData.of(new byte[] {1, 0, 0, 0, 42, 43})).encode();
        Redacted r = redact(datagram, Layer.IO);
        assertThat(r.redactions()).singleElement().satisfies(x -> {
            assertThat(x.why()).isEqualTo("io-data");
            assertThat(x.length()).isEqualTo(6);
        });
        IoDatagram decoded = IoDatagram.decode(r.octets());
        assertThat(decoded.connectionId()).isEqualTo(0x1234);
        assertThat(decoded.sequence()).isEqualTo(9);
    }

    @Test
    @Requirement("SEC-ERR-002")
    void routesEmbeddedRequestsAndPacketsAreFollowed() {
        CipPath tag = new CipPath(List.of(new CipPath.Symbol("Secret_Tag")));
        CipData read = MessageRouter.request(TagCodec.READ, tag, new Octets.Writer().u16(1).toData());
        CipData packet = MessageRouter.request(MultipleService.SERVICE, new CipPath(List.of(
                new CipPath.Logical(CipPath.LogicalType.CLASS, 2),
                new CipPath.Logical(CipPath.LogicalType.INSTANCE, 1))), MultipleService.encode(List.of(read, read)));
        CipData routed = ConnectionManager.unconnectedSend(packet, new com.monindo.protocol.ethip.Route(List.of(
                new CipPath.Port(2, CipData.of("10.1.2.3".getBytes(StandardCharsets.US_ASCII))),
                new CipPath.Port(1, CipData.of(new byte[] {0})))));
        Redacted r = redact(rr(routed), Layer.ENCAPSULATION);
        String text = new String(r.octets(), StandardCharsets.ISO_8859_1);
        assertThat(text).doesNotContain("Secret").doesNotContain("10.1.2.3");
        assertThat(r.redactions()).extracting(Redaction::why).contains("symbol", "address");
    }

    @Test
    @Requirement("SEC-ERR-002")
    void namesOfTheTagListAreReplaced() {
        CipData page = new Octets.Writer().u32(1).u16(5).latin1("Alpha").u16(0xC4).u32(9).u16(4).latin1("Beta")
                .u16(0xC4).toData();
        CipData reply = MessageRouter.reply(new MessageRouter.Reply(TagCodec.INSTANCE_LIST, CipStatus.SUCCESS,
                page));
        String text = new String(redact(reply.bytes(), Layer.CIP).octets(), StandardCharsets.ISO_8859_1);
        assertThat(text).doesNotContain("Alpha").doesNotContain("Beta").contains("xxxxx").contains("xxxx");
    }

    @Test
    @Requirement("SEC-ERR-002")
    void aForwardOpenKeepsItsNumbersAndRedactsItsPath() {
        CipData path = CipData.of(EPath.encode(new CipPath(List.of(
                new CipPath.Port(2, CipData.of("192.168.7.9".getBytes(StandardCharsets.US_ASCII))),
                new CipPath.Logical(CipPath.LogicalType.CLASS, 2),
                new CipPath.Logical(CipPath.LogicalType.INSTANCE, 1)))));
        ConnectionManager.ForwardOpen open = new ConnectionManager.ForwardOpen(false, 0, 0x55667788L,
                new ConnectionManager.Triad(7, 0x1234, 0xCAFE), 1, 100_000, 0x43F4, 100_000, 0x43F4, 0xA3, path);
        byte[] message = MessageRouter.request(ConnectionManager.FORWARD_OPEN, ConnectionManager.PATH,
                ConnectionManager.encode(open)).bytes();
        Redacted r = redact(message, Layer.CIP);
        assertThat(new String(r.octets(), StandardCharsets.US_ASCII)).doesNotContain("192.168");
        ConnectionManager.ForwardOpen decoded = ConnectionManager.decodeForwardOpen(
                MessageRouter.parseRequest(CipData.of(r.octets())).data(), false);
        assertThat(decoded.triad()).isEqualTo(open.triad());
        assertThat(decoded.connectionPath().length()).isEqualTo(path.length());
    }

    @Test
    @Requirement("SEC-ERR-002")
    void randomAndDamagedMessagesNeverThrowAndKeepTheirLength() {
        Random random = new Random(62443);
        byte[] seed = rr(MessageRouter.request(TagCodec.READ, new CipPath(List.of(new CipPath.Symbol("Tag"))),
                new Octets.Writer().u16(1).toData()));
        for (int i = 0; i < 20_000; i++) {
            byte[] octets = i % 2 == 0 ? new byte[random.nextInt(200)] : seed.clone();
            if (i % 2 == 0) {
                random.nextBytes(octets);
                if (octets.length >= 2 && i % 4 == 0) {
                    octets[0] = (byte) 0x6F;
                    octets[1] = 0;
                }
            } else {
                octets[random.nextInt(octets.length)] = (byte) random.nextInt();
            }
            for (Layer layer : Layer.values()) {
                Redacted r = redact(octets, layer);
                assertThat(r.octets()).hasSameSizeAs(octets);
                assertThat(r.redactions().size()).isLessThanOrEqualTo(MessageRedaction.MAX_REDACTIONS);
                for (Redaction x : r.redactions()) {
                    assertThat(x.offset()).isBetween(0, octets.length - 1);
                    assertThat(x.offset() + x.length()).isLessThanOrEqualTo(octets.length);
                }
            }
        }
    }

    @Test
    @Requirement("SEC-ERR-002")
    void manyNamesEndInOneBlankedRangeWithinTheBound() {
        Octets.Writer page = new Octets.Writer();
        for (int i = 1; i <= 400; i++) {
            page.u32(i).u16(4).latin1("T" + String.format("%03d", i)).u16(0xC4);
        }
        CipData reply = MessageRouter.reply(new MessageRouter.Reply(TagCodec.INSTANCE_LIST, CipStatus.SUCCESS,
                page.toData()));
        Redacted r = redact(reply.bytes(), Layer.CIP);
        assertThat(r.redactions()).hasSizeLessThanOrEqualTo(MessageRedaction.MAX_REDACTIONS);
        assertThat(new String(r.octets(), StandardCharsets.US_ASCII)).doesNotContainPattern("T[0-9]{3}");
    }
}
