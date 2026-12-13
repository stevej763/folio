package app.newstracker.trading212;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BrokerOrderRepository extends JpaRepository<BrokerOrder, Long> {

    List<BrokerOrder> findBySymbolOrderByFilledAtDesc(String symbol);

    List<BrokerOrder> findTop100ByOrderByFilledAtDesc();

    @Query("select o.orderId from BrokerOrder o where o.account = :account and o.orderId in :ids")
    Set<Long> findExistingIds(BrokerAccount account, Collection<Long> ids);

    long countByAccount(BrokerAccount account);
}
