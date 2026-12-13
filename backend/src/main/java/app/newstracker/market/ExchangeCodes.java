package app.newstracker.market;

import java.util.Map;

/** Maps Yahoo exchange codes to ISO 10383 MICs. */
public final class ExchangeCodes {

    private static final Map<String, String> YAHOO_TO_MIC = Map.ofEntries(
            Map.entry("LSE", "XLON"),
            Map.entry("NMS", "XNAS"),
            Map.entry("NGM", "XNAS"),
            Map.entry("NCM", "XNAS"),
            Map.entry("NAS", "XNAS"),
            Map.entry("NYQ", "XNYS"),
            Map.entry("ASE", "XASE"),
            Map.entry("PCX", "ARCX"),
            Map.entry("BTS", "BATS"));

    private ExchangeCodes() {
    }

    public static String micForYahoo(String yahooExchange) {
        return yahooExchange == null ? null : YAHOO_TO_MIC.get(yahooExchange);
    }
}
