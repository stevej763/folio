package app.newstracker.news;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Deletes articles older than the retention period (default 6 months) unless they are marked as
 * kept. Runs nightly; links to companies are removed with them. Filings are not affected.
 */
@Service
public class ArticleRetention {

    private static final Logger log = LoggerFactory.getLogger(ArticleRetention.class);

    private final JdbcTemplate jdbc;
    private final int months;
    private volatile LastRun lastRun;

    public ArticleRetention(JdbcTemplate jdbc, @Value("${app.retention.article-months:6}") int months) {
        if (months < 1) {
            throw new IllegalStateException("app.retention.article-months must be at least 1");
        }
        this.jdbc = jdbc;
        this.months = months;
    }

    public record LastRun(Instant at, Instant cutoff, int deleted) {
    }

    public record Status(int months, Instant cutoff, LastRun lastRun) {
    }

    @Scheduled(cron = "${app.retention.cron:0 30 3 * * *}", zone = "Europe/London")
    public LastRun prune() {
        Instant cutoff = cutoff();
        int deleted = jdbc.update("delete from article where published_at < ? and not kept", java.sql.Timestamp.from(cutoff));
        LastRun run = new LastRun(Instant.now(), cutoff, deleted);
        lastRun = run;
        log.info("Retention: deleted {} article(s) published before {} that were not kept", deleted, cutoff);
        return run;
    }

    public Status status() {
        return new Status(months, cutoff(), lastRun);
    }

    private Instant cutoff() {
        return ZonedDateTime.now(ZoneOffset.UTC).minusMonths(months).toInstant();
    }
}
