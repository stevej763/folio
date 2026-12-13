package app.newstracker.fca;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RnsTypesTest {

    @Test
    void routineAnnouncementsAreNoisy() {
        assertThat(RnsTypes.isNoisy("Transaction in Own Shares")).isTrue();
        assertThat(RnsTypes.isNoisy("Total Voting Rights")).isTrue();
        assertThat(RnsTypes.isNoisy("Form 8.3 - Vodafone Group plc")).isTrue();
        assertThat(RnsTypes.isNoisy("Form 8.5 (EPT/RI)")).isTrue();
        assertThat(RnsTypes.isNoisy("Holding(s) in Company")).isTrue();
    }

    @Test
    void substantiveAnnouncementsAreNot() {
        assertThat(RnsTypes.isNoisy("Trading Statement")).isFalse();
        assertThat(RnsTypes.isNoisy("Half-year Financial Report")).isFalse();
        assertThat(RnsTypes.isNoisy("Director/PDMR Shareholding")).isFalse();
        assertThat(RnsTypes.isNoisy("Directorate change")).isFalse();
        assertThat(RnsTypes.isNoisy("Acquisition")).isFalse();
        assertThat(RnsTypes.isNoisy(null)).isFalse();
    }
}
