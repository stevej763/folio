package app.folio.summary;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import app.folio.filing.Filing;

/** The summary work queue (filing_summary_job) and the summaries it writes onto filings. */
@Repository
public class SummaryJobs {

    static final int MAX_ATTEMPTS = 3;

    private final NamedParameterJdbcTemplate jdbc;

    public SummaryJobs(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record Job(long filingId, String company, Filing.Source source, String type, String title, String url) {
    }

    /**
     * Queues the RNS filings worth summarising that have no job yet: not routine, not a blank proxy form, for a
     * company on the watchlist, filed since {@code since}. {@code filingIds} narrows it; null means all.
     */
    // Its own transaction: the ingest listener calls this after the filings' transaction has committed.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int queue(List<Long> filingIds, Instant since, Instant now) {
        if (filingIds != null && filingIds.isEmpty()) {
            return 0;
        }
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("since", Timestamp.from(since))
                .addValue("now", Timestamp.from(now));
        String only = "";
        if (filingIds != null) {
            only = " and f.id in (:ids)";
            p.addValue("ids", filingIds);
        }
        return jdbc.update("""
                insert into filing_summary_job (filing_id, status, updated_at)
                select f.id, 'PENDING', :now
                from filing f
                join watchlist_item w on w.company_id = f.company_id
                where f.source = 'FCA_NSM' and not f.noisy and lower(trim(f.type)) <> 'proxy form'
                  and f.filed_at >= :since and f.summary is null
                """ + only + " on conflict (filing_id) do nothing", p);
    }

    /** Jobs still to do, newest filing first. */
    List<Job> due(Instant since, int limit) {
        return jdbc.query("""
                select f.id, c.name, f.source, f.type, f.title, f.url
                from filing_summary_job j
                join filing f on f.id = j.filing_id
                join company c on c.id = f.company_id
                join watchlist_item w on w.company_id = c.id
                where (j.status = 'PENDING' or (j.status = 'FAILED' and j.attempts < :max))
                  and f.filed_at >= :since
                order by f.filed_at desc, f.id desc
                limit :limit
                """, new MapSqlParameterSource("max", MAX_ATTEMPTS)
                        .addValue("since", Timestamp.from(since))
                        .addValue("limit", limit),
                (rs, i) -> new Job(rs.getLong("id"), rs.getString("name"),
                        Filing.Source.valueOf(rs.getString("source")),
                        rs.getString("type"), rs.getString("title"), rs.getString("url")));
    }

    @Transactional
    public void done(long filingId, ClaudeClient.Reply reply, int promptVersion, Instant now) {
        jdbc.update("""
                update filing set summary = :summary, summarised_at = :now, summary_model = :model,
                                  summary_prompt_version = :version
                where id = :id
                """, new MapSqlParameterSource("id", filingId)
                .addValue("summary", reply.text())
                .addValue("model", reply.model())
                .addValue("version", promptVersion)
                .addValue("now", Timestamp.from(now)));
        finish(filingId, "DONE", null, reply.inputTokens(), reply.outputTokens(), now);
    }

    void skipped(long filingId, String why, long inputTokens, long outputTokens, Instant now) {
        finish(filingId, "SKIPPED", why, inputTokens, outputTokens, now);
    }

    void failed(long filingId, String error, Instant now) {
        finish(filingId, "FAILED", error, 0, 0, now);
    }

    private void finish(long filingId, String status, String error, long inputTokens, long outputTokens, Instant now) {
        jdbc.update("""
                update filing_summary_job
                set status = :status, attempts = attempts + 1, last_error = :error,
                    input_tokens = input_tokens + :in, output_tokens = output_tokens + :out, updated_at = :now
                where filing_id = :id
                """, new MapSqlParameterSource("id", filingId)
                .addValue("status", status)
                .addValue("error", error)
                .addValue("in", inputTokens)
                .addValue("out", outputTokens)
                .addValue("now", Timestamp.from(now)));
    }

    /** What has gone to the model since {@code since}: filings sent and tokens used. */
    record Usage(int items, long inputTokens, long outputTokens) {
    }

    Usage usageSince(Instant since) {
        return jdbc.queryForObject("""
                select count(*) filter (where input_tokens > 0), coalesce(sum(input_tokens), 0),
                       coalesce(sum(output_tokens), 0)
                from filing_summary_job
                where updated_at >= :since
                """, new MapSqlParameterSource("since", Timestamp.from(since)),
                (rs, i) -> new Usage(rs.getInt(1), rs.getLong(2), rs.getLong(3)));
    }

    record Counts(int pending, int done, int skipped, int failed) {
    }

    Counts counts() {
        return jdbc.queryForObject("""
                select count(*) filter (where status = 'PENDING'), count(*) filter (where status = 'DONE'),
                       count(*) filter (where status = 'SKIPPED'), count(*) filter (where status = 'FAILED')
                from filing_summary_job
                """, new MapSqlParameterSource(),
                (rs, i) -> new Counts(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4)));
    }

    /** The most recent failure still outstanding, or null. */
    String lastError() {
        return jdbc.query("""
                select last_error from filing_summary_job
                where status = 'FAILED' order by updated_at desc limit 1
                """, rs -> rs.next() ? rs.getString(1) : null);
    }
}
