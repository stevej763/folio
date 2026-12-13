package app.newstracker.news;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Blocked publishers, and what is stored (with the retention policy) for the status page. */
@RestController
@RequestMapping("/api/admin")
public class NewsAdminController {

    private final PublisherBlocklist blocklist;
    private final ArticleRetention retention;
    private final JdbcTemplate jdbc;

    public NewsAdminController(PublisherBlocklist blocklist, ArticleRetention retention, JdbcTemplate jdbc) {
        this.blocklist = blocklist;
        this.retention = retention;
        this.jdbc = jdbc;
    }

    public record BlockedPublisherDto(Long id, String name, Instant blockedAt) {
    }

    public record BlockRequest(String name) {
    }

    public record Storage(long articles, long keptArticles, long filings, Instant oldestArticle,
                          long blockedArticlesStored, ArticleRetention.Status retention) {
    }

    @GetMapping("/blocked-publishers")
    public List<BlockedPublisherDto> blocked() {
        return blocklist.list().stream().map(b -> new BlockedPublisherDto(b.getId(), b.getName(), b.getCreatedAt())).toList();
    }

    @PostMapping("/blocked-publishers")
    @ResponseStatus(HttpStatus.CREATED)
    public BlockedPublisherDto block(@RequestBody BlockRequest request) {
        BlockedPublisher b = blocklist.add(request.name());
        return new BlockedPublisherDto(b.getId(), b.getName(), b.getCreatedAt());
    }

    @DeleteMapping("/blocked-publishers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(@PathVariable Long id) {
        blocklist.remove(id);
    }

    @GetMapping("/storage")
    public Storage storage() {
        return jdbc.queryForObject("""
                select (select count(*) from article) as articles,
                       (select count(*) from article where kept) as kept,
                       (select count(*) from filing) as filings,
                       (select min(published_at) from article) as oldest,
                       (select count(*) from article a join blocked_publisher b
                          on b.name_key = lower(trim(a.publisher))) as blocked
                """, (rs, i) -> new Storage(rs.getLong("articles"), rs.getLong("kept"), rs.getLong("filings"),
                rs.getTimestamp("oldest") == null ? null : rs.getTimestamp("oldest").toInstant(),
                rs.getLong("blocked"), retention.status()));
    }
}
