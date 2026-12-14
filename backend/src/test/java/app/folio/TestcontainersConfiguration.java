package app.folio;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import org.flywaydb.core.Flyway;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Postgres for tests. By default every run starts a fresh container. Locally you can opt in to
 * keeping it between runs (see "Tests" in the README): the container is then reused, one per
 * checkout, and the schema is dropped and migrated again once per test JVM so leftover rows or
 * another branch's migrations never leak into a run. Reuse is always off when {@code CI} is set.
 */
@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

	static final boolean REUSE = org.testcontainers.utility.TestcontainersConfiguration.getInstance()
		.environmentSupportsReuse() && System.getenv("CI") == null;

	private static final AtomicBoolean SCHEMA_RESET = new AtomicBoolean();

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgresContainer() {
		PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:17"));
		if (REUSE) {
			// The label is part of the reuse key, so two worktrees never share (and wipe) one database.
			String checkout = Path.of("").toAbsolutePath().toString();
			postgres.withReuse(true).withLabel("app.folio.test-checkout", checkout);
		}
		return postgres;
	}

	@Bean
	FlywayMigrationStrategy flywayMigrationStrategy() {
		return flyway -> {
			if (REUSE && SCHEMA_RESET.compareAndSet(false, true)) {
				Flyway.configure().configuration(flyway.getConfiguration()).cleanDisabled(false).load().clean();
			}
			flyway.migrate();
		};
	}

}
