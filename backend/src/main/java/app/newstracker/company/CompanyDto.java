package app.newstracker.company;

import java.util.List;

public record CompanyDto(Long id, String ticker, String name, String cik, String exchange, String industry,
                         String logoUrl, List<String> aliases) {

    public static CompanyDto from(Company c) {
        return new CompanyDto(c.getId(), c.getTicker(), c.getName(), c.getCik(), c.getExchange(),
                c.getIndustry(), c.getLogoUrl(), List.copyOf(c.getAliases()));
    }
}
