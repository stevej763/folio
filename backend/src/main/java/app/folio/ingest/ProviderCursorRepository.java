package app.folio.ingest;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProviderCursorRepository extends JpaRepository<ProviderCursor, Long> {

    Optional<ProviderCursor> findByProviderAndCompanyId(String provider, Long companyId);

    @Query("select max(c.lastSuccessAt) from ProviderCursor c where c.provider = :provider")
    Optional<Instant> findLastSuccessAt(String provider);
}
