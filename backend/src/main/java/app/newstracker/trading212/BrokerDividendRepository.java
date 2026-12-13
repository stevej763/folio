package app.newstracker.trading212;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface BrokerDividendRepository extends JpaRepository<BrokerDividend, Long> {

    List<BrokerDividend> findBySymbolOrderByPaidOnDesc(String symbol);

    List<BrokerDividend> findAllByOrderByPaidOnDesc();

    @Query("select d.reference from BrokerDividend d where d.account = :account and d.reference in :refs")
    Set<String> findExistingReferences(BrokerAccount account, Collection<String> refs);

    long countByAccount(BrokerAccount account);

    /** Points history for a T212 ticker at the company it was matched to. */
    @Modifying
    @Transactional
    @Query("update BrokerDividend o set o.symbol = :symbol where o.brokerTicker = :ticker and (o.symbol is null or o.symbol <> :symbol)")
    int updateSymbol(String ticker, String symbol);
}
