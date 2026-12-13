package app.newstracker.market;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class CurrenciesTest {

    @Test
    void treatsYahooPenceAsGbx() {
        assertThat(Currencies.normalize("GBp")).isEqualTo("GBX");
        assertThat(Currencies.normalize("gbx")).isEqualTo("GBX");
        assertThat(Currencies.normalize("usd")).isEqualTo("USD");
        assertThat(Currencies.normalize("XYZ")).isNull();
    }

    @Test
    void convertsPenceToPounds() {
        assertThat(Currencies.major("GBp")).isEqualTo("GBP");
        assertThat(Currencies.toMajor(new BigDecimal("115.5"), "GBp")).isEqualByComparingTo("1.155");
        assertThat(Currencies.toMajor(new BigDecimal("338.65"), "USD")).isEqualByComparingTo("338.65");
    }
}
