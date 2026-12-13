package app.newstracker.trading212;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import app.newstracker.market.Market;

class Trading212SymbolsTest {

    @ParameterizedTest
    @CsvSource({
            "VODl_EQ, VOD.L, UK",
            "RRl_EQ, RR.L, UK",
            "VUSAl_EQ, VUSA.L, UK",
            "BT_Al_EQ, BT-A.L, UK",
            "BT.Al_EQ, BT-A.L, UK",
            "AAPL_US_EQ, AAPL, US",
            "BRK_B_US_EQ, BRK-B, US",
            "BRK.B_US_EQ, BRK-B, US",
    })
    void mapsLondonAndUsTickers(String ticker, String symbol, Market market) {
        assertThat(Trading212Symbols.toSymbol(ticker)).hasValueSatisfying(s -> {
            assertThat(s.symbol()).isEqualTo(symbol);
            assertThat(s.market()).isEqualTo(market);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"SAPd_EQ", "ASMLa_EQ", "MCp_EQ", "AAPL", "", "vodl_EQ", "_US_EQ"})
    void otherMarketsAndJunkAreUnmapped(String ticker) {
        assertThat(Trading212Symbols.toSymbol(ticker)).isEmpty();
    }
}
