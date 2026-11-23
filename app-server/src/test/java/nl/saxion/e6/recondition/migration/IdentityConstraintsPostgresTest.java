package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

class IdentityConstraintsPostgresTest {
  private PGSimpleDataSource source;
  private String schema;

  @BeforeEach
  void setUp() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    source = new PGSimpleDataSource();
    source.setURL(url);
    source.setUser(System.getenv("TEST_POSTGRES_USER"));
    source.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    schema = "identity_test_" + UUID.randomUUID().toString().replace("-", "");
    sql("CREATE SCHEMA " + schema);
    source.setCurrentSchema(schema);
    Flyway.configure().dataSource(source).defaultSchema(schema).locations("classpath:db/migration")
        .target("0").load().migrate();
  }

  @AfterEach
  void tearDown() throws Exception {
    if (source != null && schema != null) {
      sql("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
    }
  }

  @Test
  void migrationEnforcesIdentityConstraints() throws Exception {
    sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'one', 'One', 'one.test', 'external', 'ACTIVE', 0)");
    sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'one@test', 'issuer', 'subject', 'ACTIVE')");
    migrate();
    assertThrows(SQLException.class, () -> sql("INSERT INTO app_user(id, email, issuer, subject, status) VALUES (2, 'two@test', 'issuer', 'other', 'ACTIVE')"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (2, 1, 'two@test', 'issuer', 'subject', 'ACTIVE')"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (2, 'two', 'Two', 'two.test', 'external', 'ACTIVE', 0)"));
    sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (2, 1, 'two@test', 'other', 'subject', 'ACTIVE')");
  }

  @Test
  void migrationRejectsExistingUsersWithoutOrganization() throws Exception {
    sql("INSERT INTO app_user(id, email, issuer, subject, status) VALUES (1, 'one@test', 'issuer', 'subject', 'ACTIVE')");
    assertThrows(SQLException.class, this::migrate);
  }

  @Test
  void migrationRejectsDuplicateManagedIds() throws Exception {
    sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'one', 'One', 'one.test', 'external', 'ACTIVE', 0), (2, 'two', 'Two', 'two.test', 'external', 'ACTIVE', 0)");
    assertThrows(SQLException.class, this::migrate);
  }

  @Test
  void emailIsUniqueOnlyWithinIssuerAfterMigration() throws Exception {
    sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'one', 'One', 'one.test', 'external', 'ACTIVE', 0)");
    sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'one@test', 'issuer', 'subject', 'ACTIVE')");
    migrate();
    sql(Files.readString(Path.of("src/main/resources/db/migration/V005__user_issuer_email_unique.sql")));
    sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (2, 1, 'one@test', 'other', 'subject', 'ACTIVE')");
    assertThrows(SQLException.class, () -> sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (3, 1, 'one@test', 'issuer', 'other', 'ACTIVE')"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (3, 1, 'other@test', 'issuer', 'subject', 'ACTIVE')"));
  }

  private void migrate() throws Exception {
    sql(Files.readString(Path.of("src/main/resources/db/migration/V004__user_organization_constraints.sql")));
  }

  private void sql(String query) throws SQLException {
    try (Connection connection = source.getConnection(); var statement = connection.createStatement()) {
      statement.execute(query);
    }
  }
}