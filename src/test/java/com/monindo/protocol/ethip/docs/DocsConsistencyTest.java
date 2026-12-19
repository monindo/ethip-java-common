package com.monindo.protocol.ethip.docs;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Documentation consistency of ethip-common (see {@link DocChecks}). */
class DocsConsistencyTest {

    static final List<String> MANDATORY = List.of(
            "README.md",
            "AGENTS.md",
            "NOTICE",
            "LICENSE",
            "docs/README.md",
            "CONTRIBUTING.md",
            "SECURITY.md",
            "docs/reference/types.md",
            "docs/reference/anomaly-reports.md",
            "internal/README.md",
            "internal/compliance/IEC_62443_APPLICABILITY.md",
            "internal/compliance/IEC_62443_REQUIREMENTS_MAPPING.md",
            "internal/compliance/RESIDUAL_RISKS.md",
            "internal/compliance/SECURITY_ASSURANCE_CASE.md",
            "internal/compliance/SECURITY_LEVEL_ASSESSMENT.md",
            "internal/ethip/building.md",
            "internal/ethip/dependency-licenses.md",
            "internal/ethip/feature-matrix.md",
            "internal/ethip/interop.md",
            "internal/ethip/knowledge-base-consumption.md",
            "internal/ethip/provenance.md",
            "internal/ethip/requirement-status.csv",
            "internal/ethip/requirements-coverage.md",
            "internal/maintenance/SECURITY_INCIDENT_HANDLING.md",
            "internal/maintenance/SECURITY_PATCH_MANAGEMENT.md",
            "internal/maintenance/SECURITY_RELEASE_CHECKLIST.md",
            "internal/maintenance/SECURITY_UPDATE_POLICY.md",
            "internal/maintenance/VULNERABILITY_MANAGEMENT.md",
            "internal/security/ATTACK_SURFACE.md",
            "internal/security/DEPENDENCY_SECURITY.md",
            "internal/security/ERROR_HANDLING.md",
            "internal/security/FUZZING_STRATEGY.md",
            "internal/security/INPUT_VALIDATION.md",
            "internal/security/RESOURCE_MANAGEMENT.md",
            "internal/security/SECURE_CODING_GUIDELINES.md",
            "internal/security/SECURE_DEVELOPMENT_LIFECYCLE.md",
            "internal/security/SECURITY_ARCHITECTURE.md",
            "internal/security/SECURITY_ASSUMPTIONS.md",
            "internal/security/SECURITY_DESIGN_DECISIONS.md",
            "internal/security/SECURITY_POLICY.md",
            "internal/security/SECURITY_REQUIREMENTS.md",
            "internal/security/SECURITY_SCOPE.md",
            "internal/security/SECURITY_TEST_RESULTS.md",
            "internal/security/SECURITY_TEST_STRATEGY.md",
            "internal/security/SECURITY_VERIFICATION_MATRIX.md",
            "internal/security/STATIC_ANALYSIS.md",
            "internal/security/THREAT_MODEL.md",
            "internal/security/TRUST_BOUNDARIES.md");

    @Test
    void mandatoryDocumentsExistAndAreIndexed() throws IOException {
        DocChecks.mandatoryDocumentsExistAndAreIndexed(MANDATORY);
    }

    @Test
    void linksAndPathsResolve() throws IOException {
        DocChecks.linksAndPathsResolve();
    }

    @Test
    void publicDocumentsStayPublic() throws IOException {
        DocChecks.publicDocumentsStayPublic();
    }

    @Test
    void changelogIsCurrent() throws IOException {
        DocChecks.changelogIsCurrent();
    }

    @Test
    void securityStatusesAgreeAcrossDocuments() throws IOException {
        DocChecks.securityStatusesAgreeAcrossDocuments();
    }

    @Test
    void javadocSnippetsAreTested() throws IOException {
        DocChecks.javadocSnippetsAreTested();
    }

    @Test
    void agentsCommandsMatchTheBuild() throws IOException {
        DocChecks.agentsCommandsMatchTheBuild(List.of("`mvn -B install`", "`mvn -B verify -Psecurity-scan`",
                        "-Dtest=RequirementsCoverageTest -Dethip.regen=true", "-Dethip.kb.optional=true"),
                List.of("src/test/java/com/monindo/protocol/ethip/docs/RequirementsCoverageTest.java"));
    }
}
