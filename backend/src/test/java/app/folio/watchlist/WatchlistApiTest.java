package app.folio.watchlist;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static app.folio.TestCsrf.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import app.folio.IntegrationTest;
import app.folio.company.CompanyRepository;
import app.folio.finnhub.FinnhubModels.Profile;
import app.folio.gleif.GleifClient.LeiRecord;
import app.folio.sec.SecClient.TickerEntry;
import app.folio.yahoo.YahooClient.ChartMeta;

@WithMockUser
class WatchlistApiTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    WatchlistRepository watchlist;

    @Autowired
    CompanyRepository companies;

    @BeforeEach
    void stubProviders() {
        when(yahoo.chart(anyString())).thenReturn(Optional.empty());
        when(yahoo.chart("VOD.L")).thenReturn(Optional.of(meta("VOD.L", "GBp", "LSE", "LSE",
                "Vodafone Group Public Limited Company", "115.5")));
        when(yahoo.chart("AAPL")).thenReturn(Optional.of(meta("AAPL", "USD", "NMS", "NasdaqGS", "Apple Inc.", "338.65")));
        when(yahoo.chart("VUSA.L")).thenReturn(Optional.of(new ChartMeta("VUSA.L", "GBP", "LSE", "LSE", "ETF",
                "Vanguard S&P 500 UCITS ETF", null, new BigDecimal("98.5"), null, null, 1797007487L)));
        when(yahoo.chart("BRK-B")).thenReturn(Optional.of(meta("BRK-B", "USD", "NYQ", "NYSE",
                "Berkshire Hathaway Inc.", "560.72")));

        when(gleif.findByLegalName(anyString(), anyString())).thenReturn(List.of());
        when(gleif.findByLegalName("Vodafone Group Public Limited Company", "GB")).thenReturn(List.of(
                new LeiRecord("213800TB53ELEUKM7Q61", "VODAFONE GROUP PUBLIC LIMITED COMPANY", "01833679",
                        "ACTIVE", "ISSUED")));

        when(finnhub.isConfigured()).thenReturn(true);
        when(finnhub.profile(anyString())).thenReturn(Optional.empty());
        when(finnhub.profile("AAPL")).thenReturn(Optional.of(new Profile(
                "AAPL", "Apple Inc", "NASDAQ", "Technology", "https://logo", "https://apple.com", "USD", "US", 1.0)));
        when(sec.companyTickers()).thenReturn(Map.of("0", new TickerEntry(320193, "AAPL", "Apple Inc.")));
    }

    @AfterEach
    void cleanUp() {
        watchlist.deleteAll();
        companies.deleteAll();
    }

    @Test
    void addsLondonCompanyWithLeiAndPenceCostBasis() throws Exception {
        mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"symbol":"vod.l","status":"OWNED","shares":1000,"costBasis":98.4}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.company.symbol").value("VOD.L"))
                .andExpect(jsonPath("$.company.market").value("UK"))
                .andExpect(jsonPath("$.company.exchangeMic").value("XLON"))
                .andExpect(jsonPath("$.company.currency").value("GBX"))
                .andExpect(jsonPath("$.company.lei").value("213800TB53ELEUKM7Q61"))
                .andExpect(jsonPath("$.company.companiesHouseNumber").value("01833679"))
                .andExpect(jsonPath("$.company.cik").doesNotExist())
                .andExpect(jsonPath("$.company.aliases[1]").value("Vodafone"))
                .andExpect(jsonPath("$.costBasisCurrency").value("GBX"));

        // US-only providers are never asked about a London listing.
        verify(finnhub, never()).profile(anyString());
    }

    @Test
    void addsUsCompanyWithCikAndAcceptsDotShareClass() throws Exception {
        mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"symbol":"AAPL","status":"OWNED","shares":10,"costBasis":240,"costBasisCurrency":"gbp"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.company.market").value("US"))
                .andExpect(jsonPath("$.company.exchangeMic").value("XNAS"))
                .andExpect(jsonPath("$.company.cik").value("0000320193"))
                .andExpect(jsonPath("$.company.industry").value("Technology"))
                .andExpect(jsonPath("$.company.lei").doesNotExist())
                .andExpect(jsonPath("$.costBasisCurrency").value("GBP"));

        mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"symbol":"BRK.B","status":"WATCHING"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.company.symbol").value("BRK-B"))
                .andExpect(jsonPath("$.company.exchangeMic").value("XNYS"));

        mvc.perform(get("/api/watchlist"))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void updateAndRemove() throws Exception {
        String created = mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"symbol":"VOD.L","status":"OWNED","shares":10,"costBasis":100}
                        """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(created.replaceAll("^\\{\"id\":(\\d+).*", "$1").replaceAll("\\D.*", ""));

        mvc.perform(put("/api/watchlist/" + id).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"status":"WATCHING","notes":"sold"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WATCHING"))
                .andExpect(jsonPath("$.shares").doesNotExist())
                .andExpect(jsonPath("$.costBasisCurrency").doesNotExist());

        mvc.perform(delete("/api/watchlist/" + id).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/watchlist")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsDuplicatesUnknownUnsupportedAndInvalid() throws Exception {
        String body = """
                {"symbol":"VOD.L","status":"WATCHING"}
                """;
        mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"symbol":"NOPE.L","status":"WATCHING"}
                        """))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"symbol":"SAP.DE","status":"WATCHING"}
                        """))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"symbol":"AAPL","status":"OWNED","shares":1,"costBasis":1,"costBasisCurrency":"XYZ"}
                        """))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"symbol":"AAPL","status":"OWNED","shares":-1}
                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void classifiesEtfsFromYahooAndAcceptsAManualType() throws Exception {
        mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"symbol\":\"VUSA.L\",\"status\":\"WATCHING\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.company.assetType").value("ETF"));
        mvc.perform(post("/api/watchlist").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"symbol\":\"VOD.L\",\"status\":\"WATCHING\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.company.assetType").value("STOCK"));

        // An investment trust looks like a share to Yahoo: the user marks it as a fund.
        mvc.perform(put("/api/companies/VOD.L/asset-type").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assetType\":\"FUND\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assetType").value("FUND"));
        mvc.perform(get("/api/portfolio"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/watchlist"))
                .andExpect(jsonPath("$[?(@.company.symbol == 'VOD.L')].company.assetType").value("FUND"));

        mvc.perform(put("/api/companies/VOD.L/asset-type").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assetType\":\"BOND\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/companies/VOD.L/asset-type").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void searchPutsLondonFirstAndDropsUnsupportedMarkets() throws Exception {
        when(finnhub.search("vodafone")).thenReturn(List.of(
                new app.folio.finnhub.FinnhubModels.SymbolMatch("Vodafone Group PLC", "VOD", "VOD", "ADR"),
                new app.folio.finnhub.FinnhubModels.SymbolMatch("Vodafone Idea Ltd", "IDEA.NS", "IDEA.NS", "Common Stock"),
                new app.folio.finnhub.FinnhubModels.SymbolMatch("Vodafone Group PLC", "VOD.L", "VOD.L", "Common Stock")));

        mvc.perform(get("/api/companies/search").param("q", "vodafone"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].symbol").value("VOD.L"))
                .andExpect(jsonPath("$[0].market").value("UK"))
                .andExpect(jsonPath("$[1].symbol").value("VOD"));
    }

    private static ChartMeta meta(String symbol, String currency, String exchange, String fullExchange,
                                  String longName, String price) {
        return new ChartMeta(symbol, currency, exchange, fullExchange, "EQUITY", longName, null,
                new BigDecimal(price), null, null, 1797007487L);
    }
}
