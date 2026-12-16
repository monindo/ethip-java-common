package com.monindo.protocol.ethip.docs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The comparison of document examples with compiled sources (see {@link DocChecks}). */
class DocSnippetsTest {

    private static final List<String> SOURCES = List.of("""
            import java.util.List;
            class Example {
                void run() {
                    // first
                    var a = 1;

                    var b = 2;
                }
            }
            """);

    private static List<String> missing(String body) {
        return DocChecks.missingSnippets("text\n```java\n" + body + "```\n", SOURCES);
    }

    @Test
    void indentationAndBlankLinesDoNotCount() {
        assertThat(missing("// first\nvar a = 1;\nvar b = 2;\n")).isEmpty();
        assertThat(missing("import java.util.List;\n\nvar b = 2;\n")).isEmpty();
    }

    @Test
    void aChangedOrReorderedLineIsFound() {
        assertThat(missing("var a = 3;\n")).hasSize(1);
        assertThat(missing("var b = 2;\nvar a = 1;\n")).hasSize(1);
        assertThat(missing("import java.util.Map;\nvar a = 1;\n")).hasSize(1);
    }

    @Test
    void otherFencesAreNotChecked() {
        assertThat(DocChecks.missingSnippets("```text\nvar z = 0;\n```\n```bash\nmvn\n```\n", SOURCES)).isEmpty();
    }
}
