package com.monindo.protocol.ethip.kb;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Protocol requirements (REQ-*) and security requirements (SEC-*) a test verifies. Read by
 * {@code RequirementsCoverageTest} to generate {@code internal/ethip/requirements-coverage.md}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface Requirement {
    String[] value();
}
