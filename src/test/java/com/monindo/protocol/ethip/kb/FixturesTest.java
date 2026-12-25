package com.monindo.protocol.ethip.kb;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import java.util.stream.Stream;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;

/** The test data loads without the knowledge base. The private part is checked only in a private tree. */
class FixturesTest {

    @Test
    void publicFixturesLoadFromTheClassPath() {
        for (String registry : List.of("cip-services", "cpf-items", "encapsulation-commands", "encapsulation-status",
                "extended-status", "general-status")) {
            assertThat(Kb.array(Kb.object("registries/" + registry + ".json"), "entries")).as(registry).isNotEmpty();
        }
        assertThat(Kb.array(Kb.object("regression/frame-vectors.json"), "vectors")).hasSize(5937);
        assertThat(Kb.array(Kb.object("regression/fuzz-cases.json"), "cases")).hasSize(8);
    }

    @Test
    void privateFixturesArePresentInAPrivateTree() throws IOException {
        assertThat(Kb.privateFixture("frame-vectors.json")).isRegularFile();
        try (Stream<java.nio.file.Path> s = Files.walk(Kb.privateFixture("packet-corpus"))) {
            assertThat(s.filter(p -> p.toString().endsWith(".pcap")).count()).isEqualTo(1289);
        }
    }
}
