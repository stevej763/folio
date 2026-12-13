package app.newstracker.news;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ArticleRepository extends JpaRepository<Article, Long> {

    Optional<Article> findByUrlHash(String urlHash);

    Optional<Article> findFirstByTitleNormHashAndPublishedAtBetween(String titleNormHash, Instant from, Instant to);
}
