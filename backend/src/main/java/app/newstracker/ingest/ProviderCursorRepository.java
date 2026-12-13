package app.newstracker.ingest;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderCursorRepository extends JpaRepository<ProviderCursor, Long> {

    Optional<ProviderCursor> findByProviderAndCompanyId(String provider, Long companyId);
}
