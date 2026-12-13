package app.newstracker.filing;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FilingRepository extends JpaRepository<Filing, Long> {

    @Query("select f.externalId from Filing f where f.source = :source and f.externalId in :externalIds")
    Set<String> findExistingExternalIds(Filing.Source source, Collection<String> externalIds);

    List<Filing> findByCompanyIdOrderByFiledAtDesc(Long companyId);
}
