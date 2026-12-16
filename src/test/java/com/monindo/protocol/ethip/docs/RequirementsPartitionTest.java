package com.monindo.protocol.ethip.docs;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.ethip.kb.Kb;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
/** Every requirement of the knowledge base is listed by at least one of the three repositories. */
class RequirementsPartitionTest {

    @Test
    void everyRequirementHasAnOwner() throws IOException {
        Map<String, String> titles = RequirementsCoverage.kbTitles();
        Path siblings = Path.of(System.getProperty("ethip.siblings.dir", "..")).toAbsolutePath().normalize();
        Set<String> listed = new TreeSet<>();
        for (String repo : List.of("ethip-java-common", "ethip-java-client", "ethip-java-server")) {
            Path csv = repo.equals("ethip-java-common")
                    ? Kb.basedir().resolve("internal/ethip/requirement-status.csv")
                    : siblings.resolve(repo).resolve("internal/ethip/requirement-status.csv");
            if (Boolean.getBoolean("ethip.siblings.optional")) {
                Assumptions.assumeTrue(Files.isRegularFile(csv), "sibling not present: " + repo);
            }
            RequirementsCoverage.readStatusCsv(csv, titles).forEach(r -> listed.add(r.id()));
        }
        assertThat(listed).containsExactlyInAnyOrderElementsOf(titles.keySet());
    }
}
