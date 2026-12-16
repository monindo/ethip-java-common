package com.monindo.protocol.ethip.codec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.MalformedMessageException;
import com.monindo.protocol.ethip.kb.Requirement;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.HexFormat;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

/** Class 1 datagrams, socket address items and network connection parameters. */
class IoCodecTest {

    private static final String FIRST_DATAGRAM = "020002800800332370" + "8e01000000" + "b100080001000100000" + "0abcd";

    @Test
    @Requirement("REQ-IO-001")
    void datagramLayout() {
        IoDatagram d = new IoDatagram(0x8e702333L, 1, 1, CipData.of(HexFormat.of().parseHex("01000000abcd")));
        assertThat(HexFormat.of().formatHex(d.encode())).isEqualTo(FIRST_DATAGRAM);
        assertThat(IoDatagram.decode(d.encode())).isEqualTo(d);
    }

    @Test
    @Requirement("REQ-ROB-002")
    void truncatedAndForeignDatagramsAreRefused() {
        byte[] good = HexFormat.of().parseHex(FIRST_DATAGRAM);
        for (int length = 0; length < good.length; length++) {
            byte[] cut = java.util.Arrays.copyOf(good, length);
            assertThatThrownBy(() -> IoDatagram.decode(cut)).isInstanceOf(MalformedMessageException.class);
        }
        byte[] wrongItem = good.clone();
        wrongItem[2] = 0x01;
        assertThatThrownBy(() -> IoDatagram.decode(wrongItem)).isInstanceOf(MalformedMessageException.class);
    }

    @Property(tries = 2_000)
    @Requirement("REQ-ROB-002")
    void anyOctetsDecodeOrFailWithTheTypedError(@ForAll @Size(max = 64) byte[] octets) {
        try {
            IoDatagram.decode(octets);
        } catch (MalformedMessageException expected) {
            // The only accepted failure.
        }
    }

    @Test
    @Requirement("REQ-IO-003")
    void sequenceOrderSurvivesTheWrap() {
        assertThat(IoDatagram.isAfter(2, 1)).isTrue();
        assertThat(IoDatagram.isAfter(1, 1)).isFalse();
        assertThat(IoDatagram.isAfter(1, 2)).isFalse();
        assertThat(IoDatagram.isAfter(0, 0xFFFF_FFFFL)).isTrue();
        assertThat(IoDatagram.isAfter(0xFFFF_FFFFL, 0)).isFalse();
    }

    @Test
    @Requirement("REQ-IO-006")
    void socketAddressItem() throws Exception {
        InetSocketAddress group = new InetSocketAddress(InetAddress.getByName("239.192.2.64"), 2222);
        CipData item = SockaddrInfo.encode(group);
        assertThat(item.hex()).isEqualTo("000208aeefc002400000000000000000");
        assertThat(SockaddrInfo.decode(item)).isEqualTo(group);
        assertThatThrownBy(() -> SockaddrInfo.decode(CipData.of(new byte[15])))
                .isInstanceOf(MalformedMessageException.class);
    }

    @Test
    void networkConnectionParameters() {
        // Point to point, scheduled, fixed, 38 octets.
        assertThat(ConnectionManager.parameters(ConnectionManager.POINT_TO_POINT, 2, 38, false)).isEqualTo(0x4826);
        assertThat(ConnectionManager.parameters(ConnectionManager.MULTICAST, 0, 34, false)).isEqualTo(0x2022);
        assertThat(ConnectionManager.parameters(ConnectionManager.POINT_TO_POINT, 1, 1_000, true))
                .isEqualTo(0x4400_03E8L);
        ConnectionManager.ForwardOpen open = new ConnectionManager.ForwardOpen(true, 0, 1,
                new ConnectionManager.Triad(1, 2, 3), 1, 10_000, 0x4400_03E8L, 10_000, 0x2000_0022L,
                ConnectionManager.CLASS_1_TRIGGER, CipData.empty());
        assertThat(open.otType()).isEqualTo(ConnectionManager.POINT_TO_POINT);
        assertThat(open.toType()).isEqualTo(ConnectionManager.MULTICAST);
        assertThat(open.otSize()).isEqualTo(1_000);
        assertThat(open.transportClass()).isEqualTo(1);
        assertThat(open.redundantOwner()).isFalse();
    }
}
