package app.folio.feed;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import app.folio.feed.FeedItem.CompanyRef;
import app.folio.feed.FeedItem.Kind;
import app.folio.feed.FeedItem.Member;
import app.folio.feed.FeedQuery.Cursor;
import app.folio.feed.FeedQuery.Include;
import app.folio.filing.Filing;
import app.folio.triage.TriageSweeper;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the merged news + filings feed for companies on the watchlist. Each kind is queried with the
 * same keyset condition and the two pages are merged, so paging is stable as new items arrive.
 */
@Service
public class FeedService {

    private static final TypeReference<List<CompanyRef>> COMPANY_LIST = new TypeReference<>() { };

    private final NamedParameterJdbcTemplate jdbc;
    private final JsonMapper json;

    private final TriageSweeper triage;

    public FeedService(NamedParameterJdbcTemplate jdbc, JsonMapper json, TriageSweeper triage) {
        this.triage = triage;
        this.jdbc = jdbc;
        this.json = json;
    }

    public record Page(List<FeedItem> items, String nextCursor) {
    }

    public Page feed(FeedQuery query) {
        List<FeedItem> merged = new ArrayList<>();
        if (query.include() != Include.FILINGS) {
            merged.addAll(news(query, null));
        }
        if (query.include() != Include.NEWS && (query.text() == null || query.text().isBlank()) && !query.keptOnly()) {
            merged.addAll(filings(query, null));
        }
        merged.sort(Comparator.comparing(FeedItem::publishedAt).reversed()
                .thenComparing(FeedItem::kind)
                .thenComparing(Comparator.comparingLong(FeedItem::id).reversed()));
        List<FeedItem> page = merged.size() > query.limit() ? merged.subList(0, query.limit()) : merged;
        String next = merged.size() > query.limit() ? Cursor.of(page.getLast()).encode() : null;
        return new Page(List.copyOf(page), next);
    }

    /** Specific articles, for pushing newly ingested items to live clients. */
    public List<FeedItem> articles(Collection<Long> ids, float minRelevance) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return news(new FeedQuery(null, null, null, Include.NEWS, false, false, false, minRelevance, null, null, ids.size()), ids);
    }

    /** Specific filings (noisy ones excluded), for pushing to live clients. */
    public List<FeedItem> filings(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return filings(new FeedQuery(null, null, null, Include.FILINGS, false, false, false, 0, null, null, ids.size()), ids);
    }

    /**
     * News items, one per story: an article is left out when an earlier one of the same story passes the same
     * filters, and listed under it instead. Searches and "kept only" show every match on its own.
     */
    private List<FeedItem> news(FeedQuery q, Collection<Long> ids) {
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("minRelevance", q.minRelevance())
                .addValue("limit", q.limit() + 1);
        boolean search = q.text() != null && !q.text().isBlank();
        boolean grouped = !search && !q.keptOnly();
        StringBuilder where = new StringBuilder(shown(q, "", p));
        if (search) {
            where.append(" and a.search_vector @@ websearch_to_tsquery('english', :text)");
            p.addValue("text", q.text().trim());
        }
        if (grouped) {
            where.append(" and (a.story_id is null or not exists (select 1 from article a2"
                    + " join article_company ac2 on ac2.article_id = a2.id"
                    + " join company c2 on c2.id = ac2.company_id"
                    + " join watchlist_item w2 on w2.company_id = c2.id"
                    + " where a2.story_id = a.story_id and (a2.published_at, a2.id) < (a.published_at, a.id)"
                    + " and " + shown(q, "2", p) + "))");
        }
        if (ids != null) {
            where.append(" and a.id in (:ids)");
            p.addValue("ids", ids);
        }
        Cursor c = q.cursor();
        if (c != null) {
            p.addValue("cursorAt", Timestamp.from(c.at())).addValue("cursorId", c.id());
            // News sorts before filings at the same instant.
            where.append(c.kind() == Kind.NEWS
                    ? " and (a.published_at < :cursorAt or (a.published_at = :cursorAt and a.id < :cursorId))"
                    : " and a.published_at < :cursorAt");
        }
        String pending = triage.waiting().map(w -> {
            p.addValue("aiSince", Timestamp.from(w.since()))
                    .addValue("aiMatch", w.minMatch())
                    .addValue("aiAttempts", w.maxAttempts());
            return "bool_or(ac.triaged_at is null and ac.triage_attempts < :aiAttempts"
                    + " and ac.relevance >= :aiMatch and a.published_at >= :aiSince)";
        }).orElse("false");
        String sql = """
                select a.id, a.title, a.url, a.publisher, a.summary, a.published_at, a.kept, a.story_id,
                       %s as ai_pending,
                       json_agg(json_build_object('symbol', c.symbol, 'name', c.name, 'relevance', ac.relevance,
                                                  'aiRelevance', ac.ai_relevance)
                                order by ac.relevance desc, c.symbol) as companies
                from article a
                join article_company ac on ac.article_id = a.id
                join company c on c.id = ac.company_id
                join watchlist_item w on w.company_id = c.id
                where %s
                group by a.id
                order by a.published_at desc, a.id desc
                limit :limit
                """.formatted(pending, where);
        Map<Long, Long> storyOfItem = new HashMap<>();
        List<FeedItem> items = jdbc.query(sql, p, (rs, i) -> {
            long storyId = rs.getLong("story_id");
            if (!rs.wasNull()) {
                storyOfItem.put(rs.getLong("id"), storyId);
            }
            return new FeedItem("news-" + rs.getLong("id"), Kind.NEWS, rs.getLong("id"),
                    rs.getString("title"), rs.getString("url"), rs.getString("publisher"), rs.getString("summary"),
                    null, rs.getTimestamp("published_at").toInstant(), companies(rs), null, null, false,
                    rs.getBoolean("kept"), List.of(), rs.getBoolean("ai_pending"));
        });
        return grouped ? withAlso(q, items, storyOfItem) : items;
    }

    /** Adds to each item the other articles of its story that pass the same filters. */
    private List<FeedItem> withAlso(FeedQuery q, List<FeedItem> items, Map<Long, Long> storyOfItem) {
        if (storyOfItem.isEmpty()) {
            return items;
        }
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("minRelevance", q.minRelevance())
                .addValue("stories", storyOfItem.values());
        String sql = """
                select distinct a.id, a.story_id, a.title, a.url, a.publisher, a.published_at
                from article a
                join article_company ac on ac.article_id = a.id
                join company c on c.id = ac.company_id
                join watchlist_item w on w.company_id = c.id
                where a.story_id in (:stories) and %s
                order by a.published_at, a.id
                """.formatted(shown(q, "", p));
        Map<Long, List<Member>> stories = new HashMap<>();
        jdbc.query(sql, p, rs -> {
            stories.computeIfAbsent(rs.getLong("story_id"), k -> new ArrayList<>())
                    .add(new Member(rs.getLong("id"), rs.getString("title"), rs.getString("url"),
                            rs.getString("publisher"), rs.getTimestamp("published_at").toInstant()));
        });
        return items.stream().map(item -> {
            List<Member> others = stories.getOrDefault(storyOfItem.get(item.id()), List.of()).stream()
                    .filter(m -> m.id() != item.id()).toList();
            return others.isEmpty() ? item : item.withAlso(others);
        }).toList();
    }

    /**
     * What makes an article visible under these filters, over the tables aliased with {@code n}. Kept articles
     * stay visible under "kept only" whatever their score or AI rating; blocked publishers are hidden.
     */
    private static String shown(FeedQuery q, String n, MapSqlParameterSource p) {
        StringBuilder where = new StringBuilder(q.keptOnly() ? "a.kept" : "ac.relevance >= :minRelevance");
        where.append(" and not exists (select 1 from blocked_publisher b"
                + " where b.name_key = lower(trim(a.publisher)))");
        companyFilters(q, where, p);
        if (!q.includeOffTopic() && !q.keptOnly()) {
            where.append(onTopic(q, p));
        }
        return where.toString().replaceAll("\\b(a|ac|c|w)\\.", "$1" + n + ".");
    }

    /**
     * At least one of the companies the article would show on is not rated as off topic (unrated counts). Asked
     * of the article as a whole, so an item that stays keeps all its companies.
     */
    private static String onTopic(FeedQuery q, MapSqlParameterSource p) {
        StringBuilder company = new StringBuilder("ac.relevance >= :minRelevance");
        companyFilters(q, company, p);
        return " and exists (select 1 from article_company acr"
                + " join company cr on cr.id = acr.company_id"
                + " join watchlist_item wr on wr.company_id = cr.id"
                + " where acr.article_id = a.id and "
                + company.toString().replaceAll("\\b(ac|c|w)\\.", "$1r.")
                + " and coalesce(acr.ai_relevance, '') not in ('MENTION', 'UNRELATED'))";
    }

    private List<FeedItem> filings(FeedQuery q, Collection<Long> ids) {
        MapSqlParameterSource p = new MapSqlParameterSource().addValue("limit", q.limit() + 1);
        StringBuilder where = new StringBuilder("true");
        if (!q.includeNoisy()) {
            where.append(" and not f.noisy");
        }
        companyFilters(q, where, p);
        if (ids != null) {
            where.append(" and f.id in (:ids)");
            p.addValue("ids", ids);
        }
        Cursor c = q.cursor();
        if (c != null) {
            p.addValue("cursorAt", Timestamp.from(c.at())).addValue("cursorId", c.id());
            // Filings at the cursor's instant come after any news at that instant.
            where.append(c.kind() == Kind.FILING
                    ? " and (f.filed_at < :cursorAt or (f.filed_at = :cursorAt and f.id < :cursorId))"
                    : " and f.filed_at <= :cursorAt");
        }
        String sql = """
                select f.id, f.source, f.type, f.category, f.title, f.url, f.filed_at, f.noisy, f.summary, c.symbol, c.name
                from filing f
                join company c on c.id = f.company_id
                join watchlist_item w on w.company_id = c.id
                where %s
                order by f.filed_at desc, f.id desc
                limit :limit
                """.formatted(where);
        return jdbc.query(sql, p, (rs, i) -> new FeedItem("filing-" + rs.getLong("id"), Kind.FILING, rs.getLong("id"),
                rs.getString("title"), rs.getString("url"), sourceLabel(rs.getString("source")), null,
                rs.getString("summary"),
                rs.getTimestamp("filed_at").toInstant(),
                List.of(new CompanyRef(rs.getString("symbol"), rs.getString("name"), null, null)),
                rs.getString("type"), rs.getString("category"), rs.getBoolean("noisy"), false, List.of(), false));
    }

    private static void companyFilters(FeedQuery q, StringBuilder where, MapSqlParameterSource p) {
        if (q.status() != null) {
            where.append(" and w.status = :status");
            p.addValue("status", q.status().name());
        }
        if (q.market() != null) {
            where.append(" and c.market = :market");
            p.addValue("market", q.market().name());
        }
        if (q.symbol() != null) {
            where.append(" and c.symbol = :symbol");
            p.addValue("symbol", q.symbol());
        }
    }

    private List<CompanyRef> companies(ResultSet rs) throws SQLException {
        return json.readValue(rs.getString("companies"), COMPANY_LIST);
    }

    static String sourceLabel(String source) {
        return switch (Filing.Source.valueOf(source)) {
            case FCA_NSM -> "RNS";
            case COMPANIES_HOUSE -> "Companies House";
            case SEC -> "SEC";
        };
    }
}
