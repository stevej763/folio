package app.newstracker.trading212;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface BrokerOrderRepository extends JpaRepository<BrokerOrder, Long> {

    List<BrokerOrder> findBySymbolOrderByFilledAtDesc(String symbol);

    List<BrokerOrder> findTop100ByOrderByFilledAtDesc();

    @Query("select o.orderId from BrokerOrder o where o.account = :account and o.orderId in :ids")
    Set<Long> findExistingIds(BrokerAccount account, Collection<Long> ids);

    long countByAccount(BrokerAccount account);

    /** Points history for a T212 ticker at the company it was matched to. */
    @Modifying
    @Transactional
    @Query("update BrokerOrder o set o.symbol = :symbol where o.brokerTicker = :ticker and (o.symbol is null or o.symbol <> :symbol)")
    int updateSymbol(String ticker, String symbol);
}
