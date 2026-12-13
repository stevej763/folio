package app.newstracker.trading212;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BrokerAccountSnapshotRepository extends JpaRepository<BrokerAccountSnapshot, BrokerAccount> {
}
