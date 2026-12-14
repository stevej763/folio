package app.folio.company;

import java.util.List;

import app.folio.market.Market;

public record CompanyDto(Long id, String symbol, String baseSymbol, Market market, String exchangeMic,
                         String exchangeName, String country, String currency, String name, String lei,
                         String companiesHouseNumber, String cik, String industry, String logoUrl,
                         List<String> aliases, AssetType assetType) {

    public static CompanyDto from(Company c) {
        return new CompanyDto(c.getId(), c.getSymbol(), c.getBaseSymbol(), c.getMarket(), c.getExchangeMic(),
                c.getExchangeName(), c.getCountry(), c.getCurrency(), c.getName(), c.getLei(),
                c.getCompaniesHouseNumber(), c.getCik(), c.getIndustry(), c.getLogoUrl(),
                List.copyOf(c.getAliases()), c.getAssetType());
    }
}
