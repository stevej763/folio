package app.newstracker.market;

/** Markets the app supports. London is the primary market; the US is secondary. */
public enum Market {

    UK(".L", "XLON", "GB", "GBX"),
    US("", null, "US", "USD");

    private final String suffix;
    private final String defaultMic;
    private final String country;
    private final String defaultCurrency;

    Market(String suffix, String defaultMic, String country, String defaultCurrency) {
        this.suffix = suffix;
        this.defaultMic = defaultMic;
        this.country = country;
        this.defaultCurrency = defaultCurrency;
    }

    /** Yahoo-style symbol suffix: ".L" for London, none for the US. */
    public String suffix() {
        return suffix;
    }

    public String defaultMic() {
        return defaultMic;
    }

    public String country() {
        return country;
    }

    public String defaultCurrency() {
        return defaultCurrency;
    }
}
