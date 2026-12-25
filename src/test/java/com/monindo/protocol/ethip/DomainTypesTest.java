package com.monindo.protocol.ethip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class DomainTypesTest {

    private static void invalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void identifiersAreRanged() {
        invalid(() -> new ClassId(-1));
        invalid(() -> new InstanceId(0x1_0000_0000L));
        invalid(() -> new AttributeId(0x10000));
        invalid(() -> new ServiceCode(0x80));
        invalid(() -> CipStatus.of(256));
        invalid(() -> Route.backplane(256));
        assertThat(Route.none().isEmpty()).isTrue();
        assertThat(Route.backplane(2).hops()).hasSize(1);
    }

    @Test
    void tagNames() {
        assertThat(new TagName("Program:Main.Arr[1,2].Speed").segments()).hasSize(5);
        for (String bad : List.of("", "1x", "a..b", "a[", "a[1,2,3,4]", "a b", "x".repeat(41))) {
            invalid(() -> new TagName(bad));
        }
        assertThat(new TagName("A[3]")).hasToString("A[3]");
    }

    @Test
    void values() {
        invalid(() -> new CipValue.Integral(CipType.SINT, 128));
        invalid(() -> new CipValue.Integral(CipType.UINT, -1));
        invalid(() -> new CipValue.Integral(CipType.REAL, 1));
        invalid(() -> new CipValue.Floating(CipType.DINT, 1));
        invalid(() -> new TagValue(List.of()));
        invalid(() -> new TagValue(List.of(new CipValue.Bool(true), new CipValue.Integral(CipType.DINT, 1))));
        assertThat(CipType.ofCode(0xC4)).contains(CipType.DINT);
        assertThat(CipType.ofCode(1)).isEmpty();
        assertThat(TagValue.of(CipType.DINT, 5).elements()).hasSize(1);
    }

    @Test
    void aFiniteValueThatDoesNotFitARealIsRefused() {
        assertThatThrownBy(() -> new CipValue.Floating(CipType.REAL, 1e39))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("1.0E39 does not fit REAL");
        // The first double that rounds to infinity as a float, and the largest one that rounds to the largest float.
        double refused = 0x1.ffffffp127;
        double accepted = Math.nextDown(refused);
        assertThat(accepted).isGreaterThan(Float.MAX_VALUE);
        for (int sign : new int[] {1, -1}) {
            invalid(() -> new CipValue.Floating(CipType.REAL, sign * 1e39));
            invalid(() -> new CipValue.Floating(CipType.REAL, sign * refused));
            invalid(() -> new CipValue.Floating(CipType.REAL, sign * Double.MAX_VALUE));
            for (double value : new double[] {Float.MAX_VALUE, accepted, 0.1, Double.MIN_VALUE,
                    Double.POSITIVE_INFINITY}) {
                // The value stays the double of the caller.
                assertThat(new CipValue.Floating(CipType.REAL, sign * value).value()).isEqualTo(sign * value);
            }
            assertThat(new CipValue.Floating(CipType.LREAL, sign * Double.MAX_VALUE).value())
                    .isEqualTo(sign * Double.MAX_VALUE);
        }
        assertThat(new CipValue.Floating(CipType.REAL, Double.NaN).value()).isNaN();
    }

    @Test
    void dataIsImmutable() {
        byte[] source = {1, 2, 3, 4};
        CipData d = CipData.of(source);
        source[0] = 9;
        d.bytes()[1] = 9;
        assertThat(d.hex()).isEqualTo("01020304");
        assertThat(d.unsigned(0, 4)).isEqualTo(0x04030201L);
        assertThat(d).isEqualTo(CipData.of(new byte[] {1, 2, 3, 4})).hasSameHashCodeAs(CipData.of(d.bytes()));
        assertThat(d).hasToString("CipData[4 octets]");
        assertThatThrownBy(() -> d.unsigned(2, 4)).isInstanceOf(MalformedMessageException.class);
        invalid(() -> new CipPath.Data(CipData.of(new byte[1])));
        invalid(() -> new DeviceIdentity(-1, 0, 0, 0, 0, 0, 0, "", 0));
    }

    @Test
    void segmentsAndStructuresAreChecked() {
        invalid(() -> new CipPath.Symbol(""));
        invalid(() -> new CipPath.Symbol("\u00e9"));
        invalid(() -> new CipPath.Symbol("x".repeat(256)));
        invalid(() -> new CipPath.Port(0, CipData.of(new byte[1])));
        invalid(() -> new CipPath.Port(1, CipData.empty()));
        invalid(() -> new CipPath.Logical(CipPath.LogicalType.MEMBER, -1));
        invalid(() -> new CipValue.Structure(0x10000, CipData.empty()));
        invalid(() -> new DeviceIdentity(0, 0, 0, 256, 0, 0, 0, "", 0));
        invalid(() -> new DeviceIdentity(0, 0, 0, 0, 0, 0, -1, "", 0));
        invalid(() -> new DeviceIdentity(0, 0, 0, 0, 0, 0, 0, "x".repeat(256), 0));
        CipValue structure = new CipValue.Structure(1, CipData.of(new byte[4]));
        assertThat(TagValue.of(structure).elements()).hasSize(1);
        assertThat(CipPath.of(new ClassId(1), new InstanceId(2), new AttributeId(3)).segments()).hasSize(3);
        for (String bad : List.of("a:", "a:b:c", "a[1", "a]", "a[]", "a[x]", "a[1]b", "[1]")) {
            invalid(() -> new TagName(bad));
        }
    }

    @Test
    void failuresCarryTheirStatus() {
        assertThat(new CipException(CipStatus.of(1, 0x100)).status()).isEqualTo(CipStatus.of(1, 0x100));
        assertThat(new EncapsulationException(0x64).status()).isEqualTo(0x64);
        assertThat(List.of(new EthipTimeoutException("t"), new ConnectionClosedException("c"),
                new OverloadException("o"))).allSatisfy(e -> assertThat(e).isInstanceOf(EthipException.class));
    }
}
