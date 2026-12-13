package app.newstracker.watchlist;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import app.newstracker.IntegrationTest;
import app.newstracker.company.CompanyRepository;
import app.newstracker.finnhub.FinnhubModels.Profile;
import app.newstracker.sec.SecClient.TickerEntry;

class WatchlistApiTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    WatchlistRepository watchlist;

    @Autowired
    CompanyRepository companies;

    @BeforeEach
    void stubProviders() {
        when(finnhub.profile(anyString())).thenReturn(Optional.empty());
        when(finnhub.profile("AAPL")).thenReturn(Optional.of(new Profile(
                "AAPL", "Apple Inc.", "NASDAQ", "Technology", "https://logo", "https://apple.com", "USD", "US", 1.0)));
        when(sec.companyTickers()).thenReturn(Map.of("0", new TickerEntry(320193, "AAPL", "Apple Inc.")));
    }

    @AfterEach
    void cleanUp() {
        watchlist.deleteAll();
        companies.deleteAll();
    }

    @Test
    void addListUpdateAndRemove() throws Exception {
        String created = mvc.perform(post("/api/watchlist").contentType(MediaType.APPLICATION_JSON).content("""
                        {"ticker":"aapl","status":"OWNED","shares":10,"costBasis":150.5}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.company.ticker").value("AAPL"))
                .andExpect(jsonPath("$.company.cik").value("0000320193"))
                .andExpect(jsonPath("$.company.aliases[0]").value("Apple"))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(created.replaceAll(".*?\"id\":(\\d+).*", "$1"));

        mvc.perform(get("/api/watchlist"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].shares").value(10));

        mvc.perform(put("/api/watchlist/" + id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"status":"WATCHING","notes":"sold"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WATCHING"))
                .andExpect(jsonPath("$.shares").doesNotExist());

        mvc.perform(delete("/api/watchlist/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/watchlist")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsDuplicatesUnknownAndInvalidTickers() throws Exception {
        String body = """
                {"ticker":"AAPL","status":"WATCHING"}
                """;
        mvc.perform(post("/api/watchlist").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/watchlist").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/watchlist").contentType(MediaType.APPLICATION_JSON).content("""
                        {"ticker":"ZZZZ","status":"WATCHING"}
                        """))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/watchlist").contentType(MediaType.APPLICATION_JSON).content("""
                        {"ticker":"not a ticker!","status":"WATCHING"}
                        """))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/watchlist").contentType(MediaType.APPLICATION_JSON).content("""
                        {"ticker":"AAPL","status":"OWNED","shares":-1}
                        """))
                .andExpect(status().isBadRequest());
    }
}
