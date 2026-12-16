package com.monindo.protocol.ethip.codec;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.monindo.protocol.ethip.CipException;
import com.monindo.protocol.ethip.CipPath;
import com.monindo.protocol.ethip.CipStatus;
import com.monindo.protocol.ethip.DeviceIdentity;
import com.monindo.protocol.ethip.MalformedMessageException;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

class ElectronicKeyTest {

    private static final HexFormat HEX = HexFormat.of();

    @Test
    void encodesAndDecodesBeforeTheApplicationPath() {
        CipPath path = new CipPath(List.of(new CipPath.ElectronicKey(1, 0x0C, 0xFDE9, 2, 3, false),
                new CipPath.Logical(CipPath.LogicalType.CLASS, 2),
                new CipPath.Logical(CipPath.LogicalType.INSTANCE, 1)));
        byte[] wire = HEX.parseHex("340401000c00e9fd020320022401");
        assertArrayEquals(wire, EPath.encode(path));
        assertEquals(path, EPath.decode(wire));
    }

    @Test
    void readsTheCompatibilityBit() {
        CipPath.ElectronicKey key = (CipPath.ElectronicKey) EPath.decode(HEX.parseHex("340401000c00e9fd8203"))
                .segments().get(0);
        assertTrue(key.compatible());
        assertEquals(2, key.revisionMajor());
        assertEquals("340401000c00e9fd8203", HEX.formatHex(EPath.encode(new CipPath(List.of(key)))));
    }

    @Test
    void refusesAnotherFormatAndATruncatedKey() {
        assertThrows(MalformedMessageException.class, () -> EPath.decode(HEX.parseHex("340501000c00e9fd0203")));
        for (int length = 2; length < 10; length += 2) {
            byte[] cut = HEX.parseHex("340401000c00e9fd0203".substring(0, length * 2));
            assertThrows(MalformedMessageException.class, () -> EPath.decode(cut));
        }
    }

    @Test
    void takesTheExactKeyFromAnIdentity() {
        DeviceIdentity identity = new DeviceIdentity(1, 12, 100, 2, 3, 0, 1, "d", 3);
        assertEquals(new CipPath.ElectronicKey(1, 12, 100, 2, 3, false), CipPath.ElectronicKey.of(identity));
        assertThrows(IllegalArgumentException.class, () -> new CipPath.ElectronicKey(1, 1, 1, 128, 0, false));
    }

    @Test
    void addsADetailToACipFailure() {
        CipStatus status = CipStatus.of(1, 0x0116);
        assertEquals("CIP general status 0x1", new CipException(status).getMessage());
        assertEquals("CIP general status 0x1: why", new CipException(status, "why").getMessage());
    }
}
