package app.folio.company;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    Optional<Company> findBySymbol(String symbol);

    List<Company> findByAssetTypeIsNull();
}
