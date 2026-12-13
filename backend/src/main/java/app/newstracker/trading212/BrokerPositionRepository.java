package app.newstracker.trading212;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface BrokerPositionRepository extends JpaRepository<BrokerPosition, Long> {

    List<BrokerPosition> findByAccount(BrokerAccount account);

    @Modifying
    @Query("delete from BrokerPosition p where p.account = :account")
    void deleteByAccount(BrokerAccount account);
}
