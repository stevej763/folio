package app.folio.company;

/** What a listing is. Yahoo tells STOCK from ETF; FUND (e.g. an investment trust) is only set by hand. */
public enum AssetType {
    STOCK, ETF, FUND;

    /** The type for Yahoo's {@code instrumentType}: ETF for ETF, otherwise STOCK. */
    public static AssetType fromYahoo(String instrumentType) {
        return "ETF".equals(instrumentType) ? ETF : STOCK;
    }
}
