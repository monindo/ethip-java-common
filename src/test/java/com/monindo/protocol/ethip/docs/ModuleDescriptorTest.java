package com.monindo.protocol.ethip.docs;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
/** The JPMS boundary of ethip-common: the API is exported to all, the internal packages to client and server only, nothing is opened. */
class ModuleDescriptorTest {

    @Test
    void onlyTheApiIsExported() throws IOException {
        var d = ModuleChecks.descriptor("com.monindo.protocol.ethip.common");
        Set<String> roles = Set.of("com.monindo.protocol.ethip.client", "com.monindo.protocol.ethip.server");
        assertThat(ModuleChecks.exports(d)).isEqualTo(Map.of(
                "com.monindo.protocol.ethip", Set.of(),
                "com.monindo.protocol.ethip.diagnostics", Set.of(),
                "com.monindo.protocol.ethip.codec", roles,
                "com.monindo.protocol.ethip.registry", roles,
                "com.monindo.protocol.ethip.support", roles,
                "com.monindo.protocol.ethip.transport", roles));
        ModuleChecks.closedAndPackagesComplete(d, Set.of("java.base"));
    }
}
