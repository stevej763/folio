package app.newstracker.news;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Marking articles to keep: kept articles are never removed by the retention job. */
@RestController
@RequestMapping("/api/articles/{id}/keep")
public class ArticleController {

    private final JdbcTemplate jdbc;

    public ArticleController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void keep(@PathVariable long id) {
        requireUpdated(jdbc.update("update article set kept = true, kept_at = coalesce(kept_at, now()) where id = ?", id));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unkeep(@PathVariable long id) {
        requireUpdated(jdbc.update("update article set kept = false, kept_at = null where id = ?", id));
    }

    private static void requireUpdated(int rows) {
        if (rows == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No such article");
        }
    }
}
