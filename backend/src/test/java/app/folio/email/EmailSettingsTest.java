package app.folio.email;

import static app.folio.TestCsrf.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import app.folio.IntegrationTest;

@WithMockUser
class EmailSettingsTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void reset() {
        jdbc.update("""
                update email_settings set enabled = false, recipient = null, send_time = '07:30',
                    last_sent_on = null, last_attempt_at = null, last_error = null""");
    }

    @Test
    void startsOffWithTheDefaultTime() throws Exception {
        mvc.perform(get("/api/settings/email"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.recipient").isEmpty())
                .andExpect(jsonPath("$.sendTime").value("07:30"))
                .andExpect(jsonPath("$.mailConfigured").value(true))
                .andExpect(jsonPath("$.from").value("folio@example.test"));
    }

    @Test
    void savesTheSettings() throws Exception {
        mvc.perform(put("/api/settings/email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": true, "recipient": "  me@example.com ", "sendTime": "06:45"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recipient").value("me@example.com"));

        mvc.perform(get("/api/settings/email"))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.recipient").value("me@example.com"))
                .andExpect(jsonPath("$.sendTime").value("06:45"));
    }

    @Test
    void rejectsABadAddressAndSwitchingOnWithoutOne() throws Exception {
        mvc.perform(put("/api/settings/email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": false, "recipient": "not-an-address", "sendTime": "07:30"}"""))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/settings/email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": true, "recipient": "", "sendTime": "07:30"}"""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void needsTheCsrfToken() throws Exception {
        mvc.perform(put("/api/settings/email").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": false, "recipient": null, "sendTime": "07:30"}"""))
                .andExpect(status().isForbidden());
    }
}
