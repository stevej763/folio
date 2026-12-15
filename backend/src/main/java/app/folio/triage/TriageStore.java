package app.folio.triage;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * What triage reads and writes. The queue is the article/company links that haven't been judged yet, so a
 * judged link is never sent again.
 */
@Repository
class TriageStore {

    static final int MAX_ATTEMPTS = 3;
    /** Weaker matches than this are never shown, so they aren't worth judging. */
    static final float MIN_MATCH = 0.3f;

    /** Links still to judge: recent, strong enough to be shown, for a tracked company. */
    private static final String PENDING = """
            from article_company ac
            join article a on a.id = ac.article_id
            join watchlist_item w on w.company_id = ac.company_id
            where ac.triaged_at is null and ac.triage_attempts < :max and ac.relevance >= :minMatch
              and a.published_at >= :since
              and not exists (select 1 from blocked_publisher b where b.name_key = lower(trim(a.publisher)))
            """;

    private final NamedParameterJdbcTemplate jdbc;

    TriageStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record Company(long id, String symbol, String name, String industry) {
    }

    /** {@code storyId} is set when another company's triage has already grouped the article. */
    record Pending(long articleId, String title, String summary, String publisher, Instant publishedAt,
                   Long storyId) {
    }

    /** A story already known for a company: its earliest report. */
    record Story(long storyId, String title, Instant publishedAt, AiRelevance relevance) {
    }

    List<Company> companiesWithPending(Instant since) {
        return jdbc.query("select id, symbol, name, industry from company where id in (select ac.company_id "
                        + PENDING + ") order by id",
                pending(since), (rs, i) -> new Company(rs.getLong("id"), rs.getString("symbol"),
                        rs.getString("name"), rs.getString("industry")));
    }

    /** Oldest first, so the earliest report of a story is the one that starts it. */
    List<Pending> pending(long companyId, Instant since) {
        return jdbc.query("select a.id, a.title, a.summary, a.publisher, a.published_at, a.story_id "
                        + PENDING
                        + " and ac.company_id = :company order by a.published_at, a.id limit 500",
                pending(since).addValue("company", companyId),
                (rs, i) -> new Pending(rs.getLong("id"), rs.getString("title"), rs.getString("summary"),
                        rs.getString("publisher"), rs.getTimestamp("published_at").toInstant(),
                        rs.getObject("story_id", Long.class)));
    }

    int pendingCount(Instant since) {
        return jdbc.queryForObject("select count(*) " + PENDING, pending(since), Integer.class);
    }

    private static MapSqlParameterSource pending(Instant since) {
        return new MapSqlParameterSource("since", Timestamp.from(since))
                .addValue("max", MAX_ATTEMPTS)
                .addValue("minMatch", MIN_MATCH);
    }

    /** The company's stories with a judged report since {@code since}, oldest first. */
    List<Story> stories(long companyId, Instant since) {
        return jdbc.query("""
                select * from (
                    select distinct on (coalesce(a.story_id, a.id))
                           coalesce(a.story_id, a.id) as story, a.title, a.published_at, ac.ai_relevance
                    from article_company ac
                    join article a on a.id = ac.article_id
                    where ac.company_id = :company and ac.ai_relevance is not null and a.published_at >= :since
                    order by coalesce(a.story_id, a.id), a.published_at, a.id
                ) s order by published_at, story
                """, new MapSqlParameterSource("company", companyId).addValue("since", Timestamp.from(since)),
                (rs, i) -> new Story(rs.getLong("story"), rs.getString("title"),
                        rs.getTimestamp("published_at").toInstant(),
                        AiRelevance.valueOf(rs.getString("ai_relevance"))));
    }

    /** An article already grouped (through another company) keeps its story. */
    @Transactional
    public void judged(long companyId, long articleId, AiRelevance relevance, long storyId, Instant now) {
        MapSqlParameterSource p = new MapSqlParameterSource("company", companyId)
                .addValue("article", articleId)
                .addValue("relevance", relevance.name())
                .addValue("story", storyId)
                .addValue("now", Timestamp.from(now));
        jdbc.update("update article_company set ai_relevance = :relevance, triaged_at = :now,"
                + " triage_attempts = triage_attempts + 1 where article_id = :article and company_id = :company", p);
        jdbc.update("update article set story_id = :story where id = :article and story_id is null", p);
    }

    void failed(long companyId, List<Long> articleIds) {
        if (!articleIds.isEmpty()) {
            jdbc.update("update article_company set triage_attempts = triage_attempts + 1"
                            + " where company_id = :company and article_id in (:ids)",
                    new MapSqlParameterSource("company", companyId).addValue("ids", articleIds));
        }
    }

    void called(Instant at, int articles, long inputTokens, long outputTokens, String model, String error) {
        jdbc.update("""
                insert into triage_call (called_at, articles, input_tokens, output_tokens, model, prompt_version, error)
                values (:at, :articles, :in, :out, :model, :version, :error)
                """, new MapSqlParameterSource("at", Timestamp.from(at))
                .addValue("articles", articles)
                .addValue("in", inputTokens)
                .addValue("out", outputTokens)
                .addValue("model", model)
                .addValue("version", TriagePrompt.VERSION)
                .addValue("error", error));
    }

    /** What has gone to the model since {@code since}: requests, articles in them and tokens used. */
    record Usage(int calls, int articles, long inputTokens, long outputTokens) {
    }

    Usage usageSince(Instant since) {
        return jdbc.queryForObject("""
                select count(*), coalesce(sum(articles), 0), coalesce(sum(input_tokens), 0),
                       coalesce(sum(output_tokens), 0)
                from triage_call where called_at >= :since
                """, new MapSqlParameterSource("since", Timestamp.from(since)),
                (rs, i) -> new Usage(rs.getInt(1), rs.getInt(2), rs.getLong(3), rs.getLong(4)));
    }

    /** The latest request's error, or null if it worked. */
    String lastError() {
        return jdbc.query("select error from triage_call order by called_at desc, id desc limit 1",
                rs -> rs.next() ? rs.getString(1) : null);
    }
}
