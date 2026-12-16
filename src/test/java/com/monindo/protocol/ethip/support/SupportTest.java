package com.monindo.protocol.ethip.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.ethip.diagnostics.DiagnosticEvent;
import com.monindo.protocol.ethip.registry.StatusNames;
import java.util.ArrayList;
import java.util.List;
import com.monindo.protocol.ethip.kb.Requirement;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SEC-ERR-001")
class SupportTest {

    @Test
    @Requirement("SEC-ERR-001")
    void diagnosticsAreBoundedEscapedAndIsolated() {
        List<Runnable> queue = new ArrayList<>();
        List<DiagnosticEvent> seen = new ArrayList<>();
        Diagnostics d = new Diagnostics(seen::add, queue::add);
        for (int i = 0; i < Diagnostics.PENDING_LIMIT + 10; i++) {
            d.emit(DiagnosticEvent.Type.FAILURE, "peer", "line\nforged\u001b" + "x".repeat(500));
        }
        assertThat(queue).hasSize(Diagnostics.PENDING_LIMIT);
        queue.forEach(Runnable::run);
        assertThat(seen.get(0).detail()).startsWith("line\\u000aforged\\u001b").hasSizeLessThan(200);
        assertThat(d.statistics().count(DiagnosticEvent.Type.FAILURE)).isEqualTo(Diagnostics.PENDING_LIMIT + 10);
        Diagnostics throwing = new Diagnostics(e -> {
            throw new IllegalStateException();
        }, Runnable::run);
        throwing.emit(DiagnosticEvent.Type.REQUEST, "", "");
        assertThat(throwing.statistics().count(DiagnosticEvent.Type.HANDLER_ERROR)).isOne();
    }

    @Test
    @Requirement("SEC-RES-001")
    void rateLimiterBoundsTotalAndPeer() {
        RateLimiter r = new RateLimiter(3, 2);
        long t = 5_000_000_000L;
        assertThat(r.acquire("a", t)).isTrue();
        assertThat(r.acquire("a", t)).isTrue();
        assertThat(r.acquire("a", t)).isFalse();
        assertThat(r.acquire("b", t)).isTrue();
        assertThat(r.acquire("c", t)).isFalse();
        assertThat(r.acquire("a", t + 1_000_000_000L)).isTrue();
    }

    @Test
    void unknownStatusKeepsItsNumber() {
        assertThat(StatusNames.general(0x14)).isEqualTo("attribute not supported");
        assertThat(StatusNames.general(0x99)).isEqualTo("status 153");
        assertThat(StatusNames.general()).containsEntry(5, "path destination unknown").doesNotContainKey(35);
    }
}
