package com.monindo.protocol.ethip.codec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.CipPath;
import com.monindo.protocol.ethip.CipStatus;
import com.monindo.protocol.ethip.CipType;
import com.monindo.protocol.ethip.CipValue;
import com.monindo.protocol.ethip.DeviceIdentity;
import com.monindo.protocol.ethip.EthipException;
import com.monindo.protocol.ethip.MalformedMessageException;
import com.monindo.protocol.ethip.Route;
import com.monindo.protocol.ethip.TagValue;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.function.Consumer;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import com.monindo.protocol.ethip.kb.Requirement;
import org.junit.jupiter.api.Tag;

/** Any octets from a peer give a decoded value or an {@link EthipException}, nothing else. */
@Tag("SEC-INPUT-001")
@Tag("SEC-INPUT-002")
class CodecRobustnessTest {

    private static final List<Consumer<byte[]>> DECODERS = List.of(
            Encapsulation::decode,
            b -> Cpf.decode(new Octets.Reader(b)),
            b -> Cpf.parseMessage(CipData.of(b)),
            EPath::decode,
            b -> MessageRouter.parseRequest(CipData.of(b)),
            b -> MessageRouter.parseReply(CipData.of(b)),
            b -> MultipleService.decode(CipData.of(b)),
            b -> IdentityItem.decode(CipData.of(b)),
            b -> ConnectionManager.decodeForwardOpen(CipData.of(b), false),
            b -> ConnectionManager.decodeForwardOpen(CipData.of(b), true),
            b -> ConnectionManager.decodeForwardClose(CipData.of(b)),
            b -> ConnectionManager.decodeOpened(CipData.of(b)),
            b -> ConnectionManager.decodeUnconnectedSend(CipData.of(b)),
            b -> TagCodec.decodeValues(TagCodec.Type.of(CipType.DINT), CipData.of(b)),
            b -> TagCodec.Type.read(new Octets.Reader(b)));

    @Property(tries = 3000, seed = "20261212")
    @Requirement({"REQ-ROB-002", "SEC-INPUT-001", "SEC-INPUT-002"})
    void randomOctets(@ForAll @Size(max = 96) byte[] octets) {
        for (Consumer<byte[]> decoder : DECODERS) {
            try {
                decoder.accept(octets);
            } catch (EthipException expected) {
                assertThat(expected.getMessage()).isNotBlank();
            }
        }
    }

    /** A value that a controller sends never fails because of the range check of a REAL. */
    @Property(tries = 3000, seed = "20261212")
    @Requirement("SEC-INPUT-001")
    void everyRealDecodes(@ForAll int bits) {
        realDecodes(bits);
        // The same fraction with the largest exponent: an infinity or a NaN, quiet or signalling.
        realDecodes(bits | 0x7F80_0000);
    }

    @Example
    void specialRealsDecode() {
        for (int bits : new int[] {0x7F80_0000, 0xFF80_0000, 0x7F7F_FFFF, 0xFF7F_FFFF, 0x7FC0_0000, 0xFFC0_0000,
                0x7F80_0001, 0xFF80_0001, 0x7FFF_FFFF, 0xFFFF_FFFF, 0, 0x8000_0000, 1}) {
            realDecodes(bits);
        }
    }

    private static void realDecodes(int bits) {
        CipData octets = CipData.of(new Octets.Writer().u32(bits & 0xFFFF_FFFFL).toBytes());
        TagValue value = TagCodec.decodeValues(TagCodec.Type.of(CipType.REAL), octets);
        CipData again = TagCodec.encodeValues(value);
        if (Float.isNaN(Float.intBitsToFloat(bits))) {
            // The conversion to a double can make a signalling NaN quiet.
            assertThat(Float.intBitsToFloat((int) again.unsigned(0, 4))).isNaN();
        } else {
            assertThat(again).isEqualTo(octets);
        }
    }

    @Example
    void floatingValuesRoundTrip() {
        for (double value : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Float.MAX_VALUE, -Float.MAX_VALUE}) {
            floatingRoundTrips(CipType.REAL, value);
        }
        for (double value : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1e39,
                -1e39, Double.MAX_VALUE, -Double.MAX_VALUE}) {
            floatingRoundTrips(CipType.LREAL, value);
        }
    }

    private static void floatingRoundTrips(CipType type, double value) {
        TagValue sent = TagValue.of(new CipValue.Floating(type, value));
        assertThat(TagCodec.decodeValues(TagCodec.Type.of(type), TagCodec.encodeValues(sent))).isEqualTo(sent);
    }

    @Property(tries = 500, seed = "20261212")
    @Requirement({"REQ-EPATH-001", "REQ-ROB-004"})
    void logicalPathsRoundTrip(@ForAll @IntRange(min = 0, max = 4) int type, @ForAll @IntRange(min = 0) int value) {
        CipPath.LogicalType t = CipPath.LogicalType.values()[type];
        long v = t == CipPath.LogicalType.CLASS || t == CipPath.LogicalType.ATTRIBUTE ? value & 0xFFFF : value;
        CipPath path = new CipPath(List.of(new CipPath.Logical(t, v)));
        assertThat(EPath.decode(EPath.encode(path))).isEqualTo(path);
    }

    @org.junit.jupiter.api.Test
    @Requirement("REQ-EPATH-001")
    void aClassAndAnAttributeHaveNoThirtyTwoBitForm() {
        for (CipPath.LogicalType type : List.of(CipPath.LogicalType.CLASS, CipPath.LogicalType.ATTRIBUTE)) {
            // The largest value goes in the 16-bit form.
            CipPath path = new CipPath(List.of(new CipPath.Logical(type, 0xFFFF)));
            assertThat(EPath.encode(path)).hasSize(4);
            assertThat(EPath.decode(EPath.encode(path))).isEqualTo(path);
            assertThatThrownBy(() -> new CipPath.Logical(type, 0x1_0000))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        for (CipPath.LogicalType type : List.of(CipPath.LogicalType.INSTANCE, CipPath.LogicalType.MEMBER,
                CipPath.LogicalType.CONNECTION_POINT)) {
            CipPath path = new CipPath(List.of(new CipPath.Logical(type, 0x1_0000)));
            assertThat(EPath.encode(path)).hasSize(6);
            assertThat(EPath.decode(EPath.encode(path))).isEqualTo(path);
        }
        // Class 1 and attribute 1 in the 32-bit form.
        for (int head : new int[] {0x22, 0x32}) {
            assertThatThrownBy(() -> EPath.decode(new byte[] {(byte) head, 0, 1, 0, 0, 0}))
                    .isInstanceOf(MalformedMessageException.class);
        }
    }

    @Property(tries = 500, seed = "20261212")
    void portSegmentsRoundTrip(@ForAll @IntRange(min = 1, max = 0xFFFF) int port,
            @ForAll @Size(min = 1, max = 20) byte[] link) {
        CipPath path = new CipPath(List.of(new CipPath.Port(port, CipData.of(link))));
        assertThat(EPath.encode(path).length % 2).isZero();
        assertThat(EPath.decode(EPath.encode(path))).isEqualTo(path);
    }

    @Property(tries = 200, seed = "20261212")
    void dintsRoundTrip(@ForAll @Size(min = 1, max = 50) int[] values) {
        TagValue value = new TagValue(java.util.Arrays.stream(values)
                .mapToObj(i -> (CipValue) new CipValue.Integral(CipType.DINT, i)).toList());
        assertThat(TagCodec.decodeValues(TagCodec.typeOf(value), TagCodec.encodeValues(value))).isEqualTo(value);
    }

    @org.junit.jupiter.api.Test
    @Requirement("REQ-LGX-002")
    void everyElementaryTypeRoundTrips() {
        for (CipType type : CipType.values()) {
            CipValue value = switch (type) {
                case BOOL -> new CipValue.Bool(true);
                case REAL, LREAL -> new CipValue.Floating(type, -0.5);
                default -> new CipValue.Integral(type, type.name().startsWith("U") || type.code() >= 0xD1 ? 1 : -1);
            };
            TagValue v = TagValue.of(value);
            assertThat(TagCodec.decodeValues(TagCodec.typeOf(v), TagCodec.encodeValues(v))).isEqualTo(v);
        }
        assertThatThrownBy(() -> TagCodec.decodeValues(TagCodec.Type.of(CipType.DINT), CipData.of(new byte[3])))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> TagCodec.decodeValues(new TagCodec.Type(0x99, 0), CipData.of(new byte[4])))
                .isInstanceOf(MalformedMessageException.class);
    }

    @org.junit.jupiter.api.Test
    @Requirement("REQ-LGX-021")
    void aBoolTypeFieldCanCarryItsBitNumber() {
        TagValue set = TagValue.of(new CipValue.Bool(true));
        TagValue clear = TagValue.of(new CipValue.Bool(false));
        for (int bit = 0; bit < 8; bit++) {
            TagCodec.Type type = TagCodec.Type.read(new Octets.Reader(new byte[] {(byte) 0xC1, (byte) bit}));
            assertThat(type.isStructure()).isFalse();
            // A controller answers 0xFF or 1 for a set bit.
            assertThat(TagCodec.decodeValues(type, CipData.of(new byte[] {(byte) 0xFF}))).isEqualTo(set);
            assertThat(TagCodec.decodeValues(type, CipData.of(new byte[] {1}))).isEqualTo(set);
            assertThat(TagCodec.decodeValues(type, CipData.of(new byte[] {0}))).isEqualTo(clear);
        }
        // The bits above the bit number belong to no elementary type.
        for (int code : new int[] {0x08C1, 0x10C1, 0x20C1, 0x01C4}) {
            assertThatThrownBy(() -> TagCodec.decodeValues(new TagCodec.Type(code, 0), CipData.of(new byte[4])))
                    .isInstanceOf(MalformedMessageException.class);
        }
        // A written BOOL has no bit number.
        assertThat(TagCodec.typeOf(set)).isEqualTo(new TagCodec.Type(0xC1, 0));
        assertThat(TagCodec.encodeValues(set).hex()).isEqualTo("ff");
    }

    @org.junit.jupiter.api.Test
    @Requirement({"REQ-ENCAP-001", "REQ-DISC-002", "REQ-MR-001"})
    void messagesRoundTrip() {
        ConnectionManager.Triad triad = new ConnectionManager.Triad(7, 0xFFFF, 9);
        for (boolean large : new boolean[] {false, true}) {
            var open = new ConnectionManager.ForwardOpen(large, 1, 2, triad, 2, 2_000_000,
                    ConnectionManager.classThreeParameters(500, large), 2_000_000,
                    ConnectionManager.classThreeParameters(500, large), 0xA3,
                    CipData.of(EPath.encode(ConnectionManager.PATH)));
            var back = ConnectionManager.decodeForwardOpen(ConnectionManager.encode(open), large);
            assertThat(back).isEqualTo(open);
            assertThat(back.otSize()).isEqualTo(500);
        }
        var opened = new ConnectionManager.Opened(5, 6, triad, 1000, 2000);
        assertThat(ConnectionManager.decodeOpened(ConnectionManager.encode(opened))).isEqualTo(opened);
        CipData close = ConnectionManager.encodeForwardClose(triad, CipData.of(EPath.encode(ConnectionManager.PATH)));
        assertThat(ConnectionManager.decodeForwardClose(close)).isEqualTo(triad);
        assertThat(ConnectionManager.decodeClosed(ConnectionManager.forwardCloseReply(triad))).isEqualTo(triad);
        CipData inner = CipData.of(new byte[] {1, 0, 9});
        var send = MessageRouter.parseRequest(ConnectionManager.unconnectedSend(inner, Route.backplane(3)));
        var routed = ConnectionManager.decodeUnconnectedSend(send.data());
        assertThat(routed.request()).isEqualTo(inner);
        assertThat(routed.routePath()).isEqualTo(CipData.of(new byte[] {1, 3}));
        List<CipData> messages = List.of(CipData.of(new byte[] {1}), CipData.empty(), CipData.of(new byte[] {2, 3}));
        assertThat(MultipleService.decode(MultipleService.encode(messages))).isEqualTo(messages);
        var reply = new MessageRouter.Reply(0x0E, CipStatus.of(1, 0x100), inner);
        assertThat(MessageRouter.parseReply(MessageRouter.reply(reply))).isEqualTo(reply);
        var identity = new DeviceIdentity(1, 2, 3, 4, 5, 6, 7, "name", 3);
        var address = new InetSocketAddress("192.0.2.1", 44818);
        assertThat(IdentityItem.decode(IdentityItem.encode(address, identity)))
                .isEqualTo(new IdentityItem.Decoded(address, identity));
        assertThat(IdentityItem.services(false).length()).isEqualTo(20);
        assertThat(Encapsulation.decode(Encapsulation.request(1, 2, 3, inner).encode()).data()).isEqualTo(inner);
    }

    @org.junit.jupiter.api.Test
    @Requirement("REQ-LGX-002")
    void structuresConnectedMessagesAndEncoderBounds() {
        CipData four = CipData.of(new byte[] {1, 2, 3, 4});
        TagValue structure = TagValue.of(new CipValue.Structure(0x0FCE, four));
        TagCodec.Type type = TagCodec.typeOf(structure);
        Octets.Writer w = new Octets.Writer();
        type.write(w);
        assertThat(TagCodec.Type.read(Octets.Reader.of(w.toData()))).isEqualTo(type);
        assertThat(TagCodec.decodeValues(type, TagCodec.encodeValues(structure))).isEqualTo(structure);
        CipData connected = Cpf.connected(0x01020304L, 9, four);
        assertThat(Cpf.connectedData(Cpf.parseMessage(connected)))
                .isEqualTo(new Cpf.Connected(0x01020304L, 9, four));
        assertThat(Cpf.unconnectedData(Cpf.parseMessage(Cpf.unconnected(10, four)))).isEqualTo(four);
        assertThatThrownBy(() -> Cpf.parseMessage(CipData.of(new byte[] {1, 0, 0, 0, 0, 0, 0, 0})))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> MultipleService.encode(java.util.Collections.nCopies(201, four)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Encapsulation.request(1, 0, 0, CipData.of(new byte[70_000])).encode())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EPath.encode(new CipPath(java.util.Collections.nCopies(5,
                new CipPath.Symbol("x".repeat(200)))))).isInstanceOf(IllegalArgumentException.class);
        assertThat(EPath.decode(EPath.encode(new CipPath(List.of(new CipPath.Data(four),
                new CipPath.Symbol("abc")))))).satisfies(p -> assertThat(p.segments()).hasSize(2));
        for (byte[] bad : new byte[][] {{(byte) 0x81, 0}, {0x00, 0}, {0x10, 0}, {0x2F, 0}, {0x23, 0},
            {(byte) 0x91, 1, 0, 0}, {0x40, 0}, {0x34, 0}}) {
            assertThatThrownBy(() -> EPath.decode(bad)).isInstanceOf(MalformedMessageException.class);
        }
    }

    @org.junit.jupiter.api.Test
    @Requirement({"REQ-ROB-002", "REQ-EPATH-002", "SEC-INPUT-001"})
    void limitsOfTheDecoders() {
        assertThatThrownBy(() -> Cpf.decode(new Octets.Reader(new byte[] {(byte) 200, 0})))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> MultipleService.decode(CipData.of(new byte[] {1, 0, 2, 0, 0})))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> EPath.decode(new byte[] {0x20})).isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> EPath.decode(new byte[] {0x22, 0, 1, 0, 0, 0}))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> Cpf.unconnectedData(List.of())).isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> Cpf.connectedData(List.of())).isInstanceOf(MalformedMessageException.class);
    }
}
