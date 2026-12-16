package app.folio.ai;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Which AI features are switched on. Read from the database each time, so a change needs no restart. */
@Service
public class AiSettings {

    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher events;

    public AiSettings(JdbcTemplate jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    public record Switches(boolean filingSummaries, boolean newsTriage) {
    }

    /** Published after the switches are saved. */
    public record Changed(Switches switches) {
    }

    public Switches get() {
        return jdbc.queryForObject("select filing_summaries, news_triage from ai_settings where id = 1",
                (rs, i) -> new Switches(rs.getBoolean(1), rs.getBoolean(2)));
    }

    /** A null leaves that switch as it is. */
    public Switches update(Boolean filingSummaries, Boolean newsTriage) {
        jdbc.update("update ai_settings set filing_summaries = coalesce(?, filing_summaries),"
                + " news_triage = coalesce(?, news_triage) where id = 1", filingSummaries, newsTriage);
        Switches saved = get();
        events.publishEvent(new Changed(saved));
        return saved;
    }
}
