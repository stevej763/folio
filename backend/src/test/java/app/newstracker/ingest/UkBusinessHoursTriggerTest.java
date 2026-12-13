package app.newstracker.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class UkBusinessHoursTriggerTest {

    @Test
    void winterUsesGmt() {
        // Monday 14 Dec 2026; London is on GMT.
        assertThat(UkBusinessHoursTrigger.isBusy(Instant.parse("2026-12-14T06:30:00Z"))).isFalse();
        assertThat(UkBusinessHoursTrigger.isBusy(Instant.parse("2026-12-14T07:00:00Z"))).isTrue();
        assertThat(UkBusinessHoursTrigger.isBusy(Instant.parse("2026-12-14T18:00:00Z"))).isFalse();
    }

    @Test
    void summerUsesBst() {
        // Wednesday 1 Jul 2026; 06:00 UTC is 07:00 BST.
        assertThat(UkBusinessHoursTrigger.isBusy(Instant.parse("2026-07-01T06:00:00Z"))).isTrue();
        assertThat(UkBusinessHoursTrigger.isBusy(Instant.parse("2026-07-01T17:30:00Z"))).isFalse();
    }

    @Test
    void weekendsAreQuiet() {
        assertThat(UkBusinessHoursTrigger.isBusy(Instant.parse("2026-12-12T10:00:00Z"))).isFalse();
    }
}
