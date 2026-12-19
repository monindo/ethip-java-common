package com.monindo.protocol.ethip.snippets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.ethip.AttributeId;
import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.CipException;
import com.monindo.protocol.ethip.CipPath;
import com.monindo.protocol.ethip.CipStatus;
import com.monindo.protocol.ethip.CipType;
import com.monindo.protocol.ethip.CipValue;
import com.monindo.protocol.ethip.ClassId;
import com.monindo.protocol.ethip.ConnectionClosedException;
import com.monindo.protocol.ethip.EthipTimeoutException;
import com.monindo.protocol.ethip.InstanceId;
import com.monindo.protocol.ethip.OverloadException;
import com.monindo.protocol.ethip.Route;
import com.monindo.protocol.ethip.TagName;
import com.monindo.protocol.ethip.TagValue;
import com.monindo.protocol.ethip.diagnostics.DiagnosticEvent;
import com.monindo.protocol.ethip.diagnostics.DiagnosticListener;
import com.monindo.protocol.ethip.diagnostics.Statistics;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import org.junit.jupiter.api.Test;

/**
 * The code examples of the Javadoc. The Javadoc shows the regions between {@code @start} and {@code @end}; the
 * assertions after a region check what its comments say.
 */
class JavadocSnippetsTest {

    @Test
    void addresses() {
        // @start region=addresses
        // Attribute 1 (vendor id) of instance 1 of the Identity object (class 0x01)
        CipPath vendorId = CipPath.of(new ClassId(0x01), new InstanceId(1), new AttributeId(1));

        // A tag of a program, with an array index and a structure member
        TagName speed = new TagName("Program:Main.Fans[2].Speed");

        // The controller in slot 0 of the chassis, behind the communication module
        Route slot0 = Route.backplane(0);
        // @end
        assertThat(vendorId.segments()).hasSize(3);
        assertThat(speed.segments()).hasSize(4);
        assertThat(slot0.hops()).hasSize(1);
    }

    @Test
    void values() {
        // @start region=values
        TagValue setpoint = TagValue.of(CipType.DINT, 1_500);
        TagValue flags = new TagValue(List.of(new CipValue.Bool(true), new CipValue.Bool(false)));

        // Octets as the device sends them: CIP numbers are little-endian
        CipData identity = CipData.of(new byte[] {0x01, 0x00, 0x0C, 0x00});
        long vendor = identity.unsigned(0, 2);     // 1
        long deviceType = identity.unsigned(2, 2); // 12
        // @end
        assertThat(setpoint.elements()).containsExactly(new CipValue.Integral(CipType.DINT, 1_500));
        assertThat(flags.elements()).hasSize(2);
        assertThat(vendor).isEqualTo(1);
        assertThat(deviceType).isEqualTo(12);
    }

    @Test
    void outOfRangeIsRefused() {
        assertThatThrownBy(() -> {
            // @start region=refused
            CipValue value = new CipValue.Integral(CipType.SINT, 200);  // IllegalArgumentException: SINT is -128 to 127
            // @end
            assertThat(value).isNull();
        }).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("SINT");
    }

    private static String text(CipValue value) {
        // @start region=match
        String text = switch (value) {
            case CipValue.Bool b -> Boolean.toString(b.value());
            case CipValue.Integral i -> i.type() + " " + i.value();
            case CipValue.Floating f -> f.type() + " " + f.value();
            case CipValue.Structure s -> "structure 0x" + Integer.toHexString(s.handle()) + ", "
                    + s.data().length() + " octets";
        };
        // @end
        return text;
    }

    @Test
    void match() {
        assertThat(text(new CipValue.Integral(CipType.INT, -3))).isEqualTo("INT -3");
        assertThat(text(new CipValue.Bool(true))).isEqualTo("true");
        assertThat(text(new CipValue.Floating(CipType.REAL, 1.5))).isEqualTo("REAL 1.5");
        assertThat(text(new CipValue.Structure(0x0FCE, CipData.of(new byte[4]))))
                .isEqualTo("structure 0xfce, 4 octets");
    }

    private final List<String> seen = new ArrayList<>();

    private void use(CipData value) {
        seen.add("value " + value.hex());
    }

    private void report(String problem) {
        seen.add(problem);
    }

    private void handle(CompletionStage<CipData> request) {
        // @start region=errors
        try {
            CipData value = request.toCompletableFuture().join();
            use(value);
        } catch (CompletionException e) {
            switch (e.getCause()) {
                case CipException refused -> report("refused: " + refused.status());
                case EthipTimeoutException late -> report("no answer in time");
                case ConnectionClosedException closed -> report("connection lost");
                case OverloadException busy -> report("too many requests");
                default -> throw e;
            }
        }
        // @end
    }

    @Test
    void errors() {
        handle(CompletableFuture.completedFuture(CipData.of(new byte[] {0x2A})));
        handle(CompletableFuture.failedFuture(new CipException(CipStatus.of(0x05))));
        handle(CompletableFuture.failedFuture(new EthipTimeoutException("late")));
        handle(CompletableFuture.failedFuture(new ConnectionClosedException("gone")));
        handle(CompletableFuture.failedFuture(new OverloadException("full")));
        assertThat(seen).containsExactly("value 2a", "refused: " + CipStatus.of(0x05), "no answer in time",
                "connection lost", "too many requests");
        CompletableFuture<CipData> other = CompletableFuture.failedFuture(new IllegalStateException("bug"));
        assertThatThrownBy(() -> handle(other)).isInstanceOf(CompletionException.class);
    }

    @Test
    void diagnostics() {
        List<String> warnings = new ArrayList<>();
        // @start region=listener
        DiagnosticListener listener = event -> {
            if (event.type().name().startsWith("SECURITY_")) {
                warnings.add(event.type() + " from " + event.peer() + ": " + event.detail());
            }
        };
        // @end
        listener.onEvent(new DiagnosticEvent(DiagnosticEvent.Type.SECURITY_MALFORMED, "192.0.2.7:44818", "short"));
        listener.onEvent(new DiagnosticEvent(DiagnosticEvent.Type.REQUEST, "192.0.2.7:44818", ""));
        assertThat(warnings).containsExactly("SECURITY_MALFORMED from 192.0.2.7:44818: short");

        Statistics statistics = new Statistics(Map.of(DiagnosticEvent.Type.TIMEOUT, 3L));
        // @start region=statistics
        long timeouts = statistics.count(DiagnosticEvent.Type.TIMEOUT);
        long refused = statistics.count(DiagnosticEvent.Type.SECURITY_REFUSED); // 0 when none
        // @end
        assertThat(timeouts).isEqualTo(3);
        assertThat(refused).isZero();
    }
}
