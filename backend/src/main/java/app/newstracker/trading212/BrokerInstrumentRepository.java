package app.newstracker.trading212;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BrokerInstrumentRepository extends JpaRepository<BrokerInstrument, String> {

    List<BrokerInstrument> findByCompanyIdIsNull();
}
