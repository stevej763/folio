package app.folio.company;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import app.folio.market.Market;
import app.folio.market.Symbols.ParsedSymbol;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "company")
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Yahoo-style symbol: VOD.L, BT-A.L, AAPL, BRK-B. */
    @Column(nullable = false, unique = true)
    private String symbol;

    @Column(nullable = false)
    private String baseSymbol;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Market market;

    private String exchangeMic;
    private String exchangeName;

    @Column(nullable = false)
    private String country;

    /** Quote currency: GBX (pence) for London, USD for the US. */
    @Column(nullable = false)
    private String currency;

    @Column(nullable = false)
    private String name;

    private String lei;

    private String companiesHouseNumber;

    private String cik;

    private String industry;
    private String logoUrl;

    /** Null until classified. */
    @Enumerated(EnumType.STRING)
    private AssetType assetType;

    /** Other names the company goes by in headlines, used for keyword matching. */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]", nullable = false)
    private List<String> aliases = new ArrayList<>();

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    protected Company() {
    }

    public Company(ParsedSymbol symbol, String name, String currency) {
        this.symbol = symbol.symbol();
        this.baseSymbol = symbol.base();
        this.market = symbol.market();
        this.country = symbol.market().country();
        this.exchangeMic = symbol.market().defaultMic();
        this.name = name;
        this.currency = currency;
    }

    public ParsedSymbol parsedSymbol() {
        return new ParsedSymbol(symbol, baseSymbol, market);
    }

    public Long getId() {
        return id;
    }

    public String getSymbol() {
        return symbol;
    }

    public String getBaseSymbol() {
        return baseSymbol;
    }

    public Market getMarket() {
        return market;
    }

    public String getExchangeMic() {
        return exchangeMic;
    }

    public void setExchangeMic(String exchangeMic) {
        this.exchangeMic = exchangeMic;
    }

    public String getExchangeName() {
        return exchangeName;
    }

    public void setExchangeName(String exchangeName) {
        this.exchangeName = exchangeName;
    }

    public String getCountry() {
        return country;
    }

    public String getCurrency() {
        return currency;
    }

    public String getName() {
        return name;
    }

    public String getLei() {
        return lei;
    }

    public void setLei(String lei) {
        this.lei = lei;
    }

    public String getCompaniesHouseNumber() {
        return companiesHouseNumber;
    }

    public void setCompaniesHouseNumber(String companiesHouseNumber) {
        this.companiesHouseNumber = companiesHouseNumber;
    }

    public String getCik() {
        return cik;
    }

    public void setCik(String cik) {
        this.cik = cik;
    }

    public String getIndustry() {
        return industry;
    }

    public void setIndustry(String industry) {
        this.industry = industry;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public void setLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
    }

    public List<String> getAliases() {
        return aliases;
    }

    public void setAliases(List<String> aliases) {
        this.aliases = new ArrayList<>(aliases);
    }

    public AssetType getAssetType() {
        return assetType;
    }

    public void setAssetType(AssetType assetType) {
        this.assetType = assetType;
    }
}
