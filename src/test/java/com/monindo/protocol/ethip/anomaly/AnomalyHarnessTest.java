package com.monindo.protocol.ethip.anomaly;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.ethip.CipData;
import com.monindo.protocol.ethip.codec.Cpf;
import com.monindo.protocol.ethip.codec.Encapsulation;
import com.monindo.protocol.ethip.diagnostics.DiagnosticEvent;
import com.monindo.protocol.ethip.kb.Requirement;
import com.monindo.protocol.ethip.support.AnomalyReports;
import com.monindo.protocol.ethip.support.MessageRedaction;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The validator, the replay and the fixtures that the maintainers use on a report from an issue. */
@Tag("SEC-ERR-002")
class AnomalyHarnessTest {

    @TempDir
    Path dir;

    /** The JSON of a real report: a SendRRData reply whose item list is cut. */
    private static String reportJson() {
        List<String> lines = new ArrayList<>();
        AnomalyReports a = new AnomalyReports("client", Runnable::run, lines::add, Map.of(), System::nanoTime);
        byte[] message = Encapsulation.request(Encapsulation.SEND_RR_DATA, 1, 1,
                Cpf.unconnected(0, CipData.of(new byte[] {(byte) 0xCC, 0, 0, 0}))).encode();
        byte[] cut = java.util.Arrays.copyOf(message, message.length - 2);
        cut[2] = (byte) (cut.length - 24);
        InetSocketAddress peer = new InetSocketAddress(InetAddress.getLoopbackAddress(), 44818);
        a.receive(peer, () -> cut, MessageRedaction.Layer.ENCAPSULATION, "tcp", true,
                () -> a.reported(DiagnosticEvent.Type.SECURITY_MALFORMED, "", "reply does not decode"));
        String line = lines.get(0);
        return line.substring(line.indexOf("{\"schema\""));
    }

    @Test
    @Requirement("SEC-ERR-002")
    void aReportIsCheckedStrictly() {
        String json = reportJson();
        AnomalyReport r = AnomalyReport.parse(json, false);
        assertThat(r.event().stage()).isEqualTo("cpf");
        assertThat(AnomalyReplay.replay(r)).isInstanceOf(AnomalyReplay.Outcome.Refused.class);
        String hex = json.substring(json.indexOf("\"hex\":\"") + 7, json.indexOf("\"", json.indexOf("\"hex\":\"") + 7));
        String changed = json.replace(hex, hex.substring(0, hex.length() - 2) + "ff");
        assertThatThrownBy(() -> AnomalyReport.parse(changed, false)).hasMessageContaining("sha256");
        assertThatThrownBy(() -> AnomalyReport.parse(json.replace("{\"schema\"", "{\"run\":\"x\",\"schema\""), false))
                .hasMessageContaining("unknown key \"run\"");
        assertThatThrownBy(() -> AnomalyReport.parse(json.replace("{\"schema\"", "{\"id\":\"00000000\",\"schema\""),
                false)).hasMessageContaining("duplicate key");
        assertThatThrownBy(() -> AnomalyReport.parse(json.replace("\"role\":\"client\"", "\"role\":\"node\""), false))
                .hasMessageContaining("role");
        assertThatThrownBy(() -> AnomalyReport.parse(json.substring(0, json.length() - 1) + ",\"note\":\"x\"}", false))
                .hasMessageContaining("unknown key");
    }

    @Test
    @Requirement("SEC-ERR-002")
    void aFixtureWithoutItsOutcomeFailsAndTellsWhatTheLibraryDoes() throws Throwable {
        String json = reportJson();
        AnomalyReport r = AnomalyReport.parse(json, false);
        String fixture = "{\"issue\":\"https://github.com/monindo/ethip-java-client/issues/1\"," + json.substring(1);
        Path file = dir.resolve("cut-items-" + r.id() + ".json");
        Files.writeString(file, fixture, StandardCharsets.UTF_8);
        List<DynamicTest> tests = AnomalyFixtures.tests(dir).toList();
        assertThat(tests).hasSize(1);
        assertThatThrownBy(() -> tests.get(0).getExecutable().execute())
                .hasMessageContaining("no \"expected\" outcome yet. The library now gives: refused at stage cpf");

        Files.writeString(file, fixture.substring(0, fixture.length() - 1)
                + ",\"expected\":{\"outcome\":\"refused\",\"stage\":\"cpf\"},\"note\":\"Cut item list.\"}");
        AnomalyFixtures.tests(dir).toList().get(0).getExecutable().execute();

        Files.writeString(file, fixture.substring(0, fixture.length() - 1)
                + ",\"expected\":{\"outcome\":\"decoded\"}}");
        assertThatThrownBy(() -> AnomalyFixtures.tests(dir).toList().get(0).getExecutable().execute())
                .hasMessageContaining("but the library gives: refused at stage cpf");

        Files.move(file, dir.resolve("wrong-name.json"));
        assertThatThrownBy(() -> AnomalyFixtures.tests(dir).toList().get(0).getExecutable().execute())
                .hasMessageContaining("must end with the report id");
    }
}
