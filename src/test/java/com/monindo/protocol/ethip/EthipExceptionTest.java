package com.monindo.protocol.ethip;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EthipExceptionTest {

    @Test
    void keepsItsMessageAndCause() {
        Throwable cause = new IllegalStateException("x");
        assertThat(new EthipException("a")).hasMessage("a").hasNoCause();
        assertThat(new EthipException("b", cause)).hasMessage("b").hasCause(cause);
    }
}
