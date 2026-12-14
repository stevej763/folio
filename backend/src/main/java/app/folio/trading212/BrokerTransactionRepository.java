package app.folio.trading212;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BrokerTransactionRepository extends JpaRepository<BrokerTransaction, Long> {

    List<BrokerTransaction> findAllByOrderByOccurredAtAsc();

    @Query("select t.reference from BrokerTransaction t where t.account = :account and t.reference in :refs")
    Set<String> findExistingReferences(BrokerAccount account, Collection<String> refs);

    long countByAccount(BrokerAccount account);
}
