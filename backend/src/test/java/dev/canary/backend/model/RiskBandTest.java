package dev.canary.backend.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link RiskBand}.
 *
 * @author Saamarth Attray
 */
class RiskBandTest {

    @Test
    void of_zero_isCalm() {
        assertThat(RiskBand.of(0)).isEqualTo(RiskBand.CALM);
    }

    @Test
    void of_thirtyNine_isCalm() {
        assertThat(RiskBand.of(39)).isEqualTo(RiskBand.CALM);
    }

    @Test
    void of_forty_isWatch() {
        assertThat(RiskBand.of(40)).isEqualTo(RiskBand.WATCH);
    }

    @Test
    void of_sixtyNine_isWatch() {
        assertThat(RiskBand.of(69)).isEqualTo(RiskBand.WATCH);
    }

    @Test
    void of_seventy_isAlarm() {
        assertThat(RiskBand.of(70)).isEqualTo(RiskBand.ALARM);
    }

    @Test
    void of_oneHundred_isAlarm() {
        assertThat(RiskBand.of(100)).isEqualTo(RiskBand.ALARM);
    }
}
