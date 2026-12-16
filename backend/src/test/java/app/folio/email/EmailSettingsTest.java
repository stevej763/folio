package app.folio.email;

import static app.folio.TestCsrf.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Date;
import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import app.folio.IntegrationTest;
import app.folio.summary.ClaudeClient;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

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
                    last_sent_on = null, last_attempt_at = null, last_error = null,
                    what_happened = false""");
        jdbc.update("""
                update email_roundup set enabled = false, last_sent_on = null, last_attempt_at = null,
                    last_error = null""");
        jdbc.update("delete from portfolio_snapshot");
        jdbc.execute("TRUNCATE filing, watchlist_item, company CASCADE");
    }

    @Test
    void switchesTheRoundupsOnAndOff() throws Exception {
        mvc.perform(get("/api/settings/email"))
                .andExpect(jsonPath("$.roundups[*].kind").value(org.hamcrest.Matchers.contains("WEEKLY", "MONTHLY",
                        "YEARLY")))
                .andExpect(jsonPath("$.roundups[0].enabled").value(false));

        mvc.perform(put("/api/settings/email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": false, "recipient": "me@example.com", "sendTime": "07:30",
                                 "roundups": {"WEEKLY": true, "YEARLY": true}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.roundups[0].enabled").value(true))
                .andExpect(jsonPath("$.roundups[1].enabled").value(false))
                .andExpect(jsonPath("$.roundups[2].enabled").value(true));

        // Leaving roundups out keeps them as they are.
        mvc.perform(put("/api/settings/email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": true, "recipient": "me@example.com", "sendTime": "07:30"}"""))
                .andExpect(jsonPath("$.roundups[0].enabled").value(true));
    }

    @Test
    void aRoundupNeedsARecipientToo() throws Exception {
        mvc.perform(put("/api/settings/email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": false, "recipient": "", "sendTime": "07:30",
                                 "roundups": {"MONTHLY": true}}"""))
                .andExpect(status().isBadRequest());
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
    void theWhatHappenedParagraphStartsOffAndKeepsItsSettingWhenLeftOut() throws Exception {
        when(claude.configured()).thenReturn(true);
        mvc.perform(get("/api/settings/email"))
                .andExpect(jsonPath("$.whatHappened").value(false))
                .andExpect(jsonPath("$.aiAvailable").value(true));

        mvc.perform(put("/api/settings/email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": false, "recipient": null, "sendTime": "07:30", "whatHappened": true}"""))
                .andExpect(jsonPath("$.whatHappened").value(true));
        mvc.perform(put("/api/settings/email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": false, "recipient": null, "sendTime": "07:30"}"""))
                .andExpect(jsonPath("$.whatHappened").value(true));
    }

    @Test
    void addsTheParagraphToTheEmailsOnlyWhenSwitchedOn() throws Exception {
        when(claude.configured()).thenReturn(true);
        when(claude.completeJson(anyString(), anyString(), anyInt(), anyMap())).thenReturn(new ClaudeClient.Reply(
                """
                {"overview": "Vodafone <raised> guidance.", "companies": []}""",
                500, 40, "claude-haiku-5-5", ClaudeClient.Stop.COMPLETE));
        jdbc.update("""
                insert into portfolio_snapshot (as_of, account, currency, total_value, cash, taken_at)
                values (?, 'ISA', 'GBP', 1234.56, 0, now())""", Date.valueOf(lastWeekday()));
        long vod = jdbc.queryForObject("""
                insert into company (symbol, base_symbol, name, market, country, currency)
                values ('VOD.L', 'VOD', 'Vodafone', 'UK', 'GB', 'GBX') returning id""", Long.class);
        jdbc.update("insert into watchlist_item (company_id, status) values (?, 'OWNED')", vod);
        jdbc.update("""
                insert into filing (company_id, source, external_id, type, title, url, filed_at)
                values (?, 'FCA_NSM', 'a', 'Results', 'Half year', 'https://example.test', now() - interval '1 minute')""",
                vod);

        mvc.perform(get("/api/settings/email/preview"))
                .andExpect(jsonPath("$.text").value(not(containsString("What happened"))));
        verify(claude, never()).completeJson(anyString(), anyString(), anyInt(), anyMap());

        jdbc.update("update email_settings set what_happened = true");
        mvc.perform(get("/api/settings/email/preview"))
                .andExpect(jsonPath("$.text").value(
                        containsString("What happened (AI generated)\nVodafone <raised> guidance.")))
                .andExpect(jsonPath("$.html").value(containsString("AI generated</span>")))
                .andExpect(jsonPath("$.html").value(containsString("Vodafone &lt;raised&gt; guidance.")));
        mvc.perform(get("/api/settings/email/preview").param("kind", "yearly"))
                .andExpect(jsonPath("$.text").value(not(containsString("What happened"))));
    }

    @Test
    void needsTheCsrfToken() throws Exception {
        mvc.perform(put("/api/settings/email").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": false, "recipient": null, "sendTime": "07:30"}"""))
                .andExpect(status().isForbidden());
    }

    @Test
    void sendsATestEmailToTheSavedRecipient() throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        jdbc.update("update email_settings set recipient = 'me@example.com'");
        LocalDate yesterday = LocalDate.now(app.folio.history.PortfolioSnapshotService.LONDON).minusDays(1);
        while (yesterday.getDayOfWeek().getValue() > 5) {
            yesterday = yesterday.minusDays(1);
        }
        jdbc.update("""
                insert into portfolio_snapshot (as_of, account, currency, total_value, cash, taken_at)
                values (?, 'ISA', 'GBP', 1234.56, 0, now())""", Date.valueOf(yesterday));

        mvc.perform(post("/api/settings/email/test").with(csrf())).andExpect(status().isNoContent());

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertThat(sent.getValue().getAllRecipients()[0].toString()).isEqualTo("me@example.com");
        assertThat(sent.getValue().getFrom()[0].toString()).contains("folio@example.test");
        assertThat(sent.getValue().getSubject()).startsWith("Daily Portfolio Update for ");
        // The logo travels with the message, under the content id the HTML points at.
        var raw = new java.io.ByteArrayOutputStream();
        sent.getValue().writeTo(raw);
        assertThat(raw.toString()).contains("Content-ID: <folio-logo>").contains("cid:folio-logo");
        // A test send isn't the day's email.
        mvc.perform(get("/api/settings/email")).andExpect(jsonPath("$.lastSentOn").isEmpty());
    }

    @Test
    void previewsTodaysEmailWithoutSendingIt() throws Exception {
        mvc.perform(get("/api/settings/email/preview"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("There are no portfolio snapshots")));

        jdbc.update("update email_settings set recipient = 'me@example.com'");
        jdbc.update("""
                insert into portfolio_snapshot (as_of, account, currency, total_value, cash, taken_at)
                values (?, 'ISA', 'GBP', 1234.56, 0, now())""", Date.valueOf(lastWeekday()));

        mvc.perform(get("/api/settings/email/preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value(org.hamcrest.Matchers.startsWith("Daily Portfolio Update for ")))
                .andExpect(jsonPath("$.from").value("folio@example.test"))
                .andExpect(jsonPath("$.to").value("me@example.com"))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.containsString("£1,234.56")))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.containsString("data:image/png;base64,")))
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.startsWith("Hi Me, ")));
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void previewsAndTestsARoundup() throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        jdbc.update("update email_settings set recipient = 'me@example.com'");
        jdbc.update("""
                insert into portfolio_snapshot (as_of, account, currency, total_value, cash, taken_at)
                values (?, 'ISA', 'GBP', 1234.56, 0, now())""", Date.valueOf(lastWeekday()));

        mvc.perform(get("/api/settings/email/preview").param("kind", "yearly"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value(org.hamcrest.Matchers.containsString("Portfolio Review")))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.containsString("£1,234.56")));
        mvc.perform(get("/api/settings/email/preview").param("kind", "fortnightly"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/settings/email/test").param("kind", "yearly").with(csrf()))
                .andExpect(status().isNoContent());
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertThat(sent.getValue().getSubject()).contains("Portfolio Review");
    }

    private static LocalDate lastWeekday() {
        LocalDate day = LocalDate.now(app.folio.history.PortfolioSnapshotService.LONDON).minusDays(1);
        while (day.getDayOfWeek().getValue() > 5) {
            day = day.minusDays(1);
        }
        return day;
    }

    @Test
    void aTestEmailNeedsARecipientAndASnapshot() throws Exception {
        mvc.perform(post("/api/settings/email/test").with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Save a recipient first."));

        jdbc.update("update email_settings set recipient = 'me@example.com'");
        mvc.perform(post("/api/settings/email/test").with(csrf()))
                .andExpect(status().isConflict());
        verify(mailSender, never()).send(any(MimeMessage.class));
    }
}
