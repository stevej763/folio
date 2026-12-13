package app.folio.news;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BlockedPublisherRepository extends JpaRepository<BlockedPublisher, Long> {

    boolean existsByNameKey(String nameKey);
}
