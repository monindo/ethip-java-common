package com.monindo.protocol.ethip.docs;

import org.junit.jupiter.api.Test;

/** Traceability of ethip-common (see {@link RequirementsCoverage}). */
class RequirementsCoverageTest {

    @Test
    void traceabilityIsConsistentAndTheMatrixIsCurrent() throws Exception {
        RequirementsCoverage.check();
    }
}
