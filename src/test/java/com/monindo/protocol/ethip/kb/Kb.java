package com.monindo.protocol.ethip.kb;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;

/**
 * Test data and the private inputs of the build.
 *
 * <p>Test data are copies ("fixtures") of the knowledge base (KB) files that the tests read, made by
 * {@code ethip-home/scripts/sync-kb-fixtures.py}: JSON on the class path under {@code /fixtures/} (shared through
 * the ethip-common test-jar); data that is not published under ethip-common's {@code src/test/fixtures/private/}. {@link
 * KbFixturesInSyncTest} keeps them equal to the KB.
 *
 * <p>The KB itself ({@code -Dethip.kb.dir}, default {@code ../ethip-specs/knowledge-base}) is read only by the tests
 * that check the repository against it. In the private repositories a missing KB fails such a test, unless
 * {@code -Dethip.kb.optional=true}, which skips it (reported as skipped, never as passed). A public source release
 * has no {@code internal/} directory: there these tests always skip.
 */
public final class Kb {

    private Kb() {
    }

    /** {@code true} in a public source release, which leaves out {@code internal/}, the KB and the siblings. */
    public static boolean publicExport() {
        return !Files.isDirectory(basedir().resolve("internal"));
    }

    /** Skips the calling test in a public source release. */
    public static void assumePrivateTree(String what) {
        Assumptions.assumeFalse(publicExport(), what + " is not part of the public source release");
    }

    public static Path dir() {
        assumePrivateTree("the knowledge base");
        String configured = System.getProperty("ethip.kb.dir");
        Path dir = configured != null ? Path.of(configured)
                : basedir().resolve("../ethip-specs/knowledge-base");
        dir = dir.toAbsolutePath().normalize();
        if (!Files.isRegularFile(dir.resolve("version.json"))) {
            String message = "knowledge base not found at " + dir + " (set -Dethip.kb.dir)";
            if (Boolean.getBoolean("ethip.kb.optional")) {
                Assumptions.abort(message);
            }
            Assertions.fail(message + "; use -Dethip.kb.optional=true to skip KB tests");
        }
        return dir;
    }

    public static Path basedir() {
        return Path.of(System.getProperty("ethip.basedir", ".")).toAbsolutePath().normalize();
    }

    /** A JSON fixture, by its KB path (for example {@code regression/fuzz-cases.json}), read from the class path. */
    public static Map<String, Object> object(String relative) {
        String resource = "/fixtures/" + relative;
        try (InputStream in = Kb.class.getResourceAsStream(resource)) {
            Assertions.assertNotNull(in, "missing test fixture " + resource
                    + " (run ethip-home/scripts/sync-kb-fixtures.py)");
            return MiniJson.object(MiniJson.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * A fixture of this repository that public releases leave out ({@code src/test/fixtures/private}). Skips the
     * calling test in a public source release.
     */
    public static Path privateFixture(String relative) {
        assumePrivateTree("the private fixtures");
        Path path = basedir().resolve("src/test/fixtures/private").resolve(relative);
        Assertions.assertTrue(Files.exists(path), "missing test fixture " + path);
        return path;
    }

    public static List<Object> array(Map<String, Object> o, String key) {
        return MiniJson.array(o.get(key));
    }

    /** The KB version, read from the KB itself: only for the tests that need the KB. */
    public static String kbVersion() {
        try {
            return (String) MiniJson.object(MiniJson.parse(dir().resolve("version.json"))).get("kb_version");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
