package app.newstracker.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import app.newstracker.IntegrationTest;

class SpaWebConfigTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void clientRoutesIncludingDottedSymbolsServeTheApp() throws Exception {
        mvc.perform(get("/company/VOD.L")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("News Tracker test shell")));
        mvc.perform(get("/watchlist")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void missingAssetsAndApiPathsStill404() throws Exception {
        mvc.perform(get("/assets/missing.js")).andExpect(status().isNotFound());
        mvc.perform(get("/api/nope")).andExpect(status().isNotFound());
    }
}
