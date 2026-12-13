package app.newstracker.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import app.newstracker.market.Symbols.ParsedSymbol;

class SymbolsTest {

    @Test
    void parsesLondonSymbols() {
        assertThat(Symbols.parse("vod.l")).isEqualTo(new ParsedSymbol("VOD.L", "VOD", Market.UK));
        assertThat(Symbols.parse("BT-A.L")).isEqualTo(new ParsedSymbol("BT-A.L", "BT-A", Market.UK));
        assertThat(Symbols.parse("BT.A.L")).isEqualTo(new ParsedSymbol("BT-A.L", "BT-A", Market.UK));
    }

    @Test
    void parsesUsSymbolsAndShareClasses() {
        assertThat(Symbols.parse("aapl")).isEqualTo(new ParsedSymbol("AAPL", "AAPL", Market.US));
        assertThat(Symbols.parse("BRK.B")).isEqualTo(new ParsedSymbol("BRK-B", "BRK-B", Market.US));
        assertThat(Symbols.parse("BRK-B")).isEqualTo(new ParsedSymbol("BRK-B", "BRK-B", Market.US));
    }

    @Test
    void rejectsUnsupportedMarketsAndJunk() {
        assertThat(Symbols.tryParse("SAP.DE")).isEmpty();
        assertThat(Symbols.tryParse("RELIANCE.NS")).isEmpty();
        assertThat(Symbols.tryParse("^FTSE")).isEmpty();
        assertThatThrownBy(() -> Symbols.parse("not a symbol")).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void mapsToFinnhubNotation() {
        assertThat(Symbols.forFinnhub(Symbols.parse("BRK-B"))).isEqualTo("BRK.B");
        assertThat(Symbols.forFinnhub(Symbols.parse("VOD.L"))).isEqualTo("VOD.L");
    }
}
