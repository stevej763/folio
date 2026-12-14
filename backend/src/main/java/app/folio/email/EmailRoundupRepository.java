package app.folio.email;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailRoundupRepository extends JpaRepository<EmailRoundup, EmailKind> {
}
