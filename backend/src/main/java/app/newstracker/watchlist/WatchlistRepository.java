package app.newstracker.watchlist;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface WatchlistRepository extends JpaRepository<WatchlistItem, Long> {

    @Query("select w from WatchlistItem w join fetch w.company c order by c.market, c.symbol")
    List<WatchlistItem> findAllWithCompany();

    boolean existsByCompanyId(Long companyId);

    java.util.Optional<WatchlistItem> findByCompanyId(Long companyId);
}
