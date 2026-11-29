package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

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
  private PGSimpleDataSource admin;
  private String database;

  @BeforeEach
  void setUp() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    admin = new PGSimpleDataSource();
    admin.setURL(url);
    admin.setUser(System.getenv("TEST_POSTGRES_USER"));
    admin.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    database = "identity_test_" + UUID.randomUUID().toString().replace("-", "");
    try (Connection connection = admin.getConnection(); var statement = connection.createStatement()) {
      statement.execute("CREATE DATABASE " + database);
    }
    source = new PGSimpleDataSource();
    source.setURL(url);
    source.setUser(System.getenv("TEST_POSTGRES_USER"));
    source.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    source.setDatabaseName(database);
    Flyway.configure().dataSource(source).defaultSchema("public").locations("classpath:db/migration")
        .target("0").load().migrate();
  }

  @AfterEach
  void tearDown() throws Exception {
    if (admin != null && database != null) {
      try (Connection connection = admin.getConnection(); var statement = connection.createStatement()) {
        statement.execute("DROP DATABASE IF EXISTS " + database);
      }
    }
  }

  @Test
  void baselineEnforcesIdentityConstraints() throws Exception {
    sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'one', 'One', 'one.test', 'external', 'ACTIVE', 0)");
    sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'one@test', 'issuer', 'subject', 'ACTIVE')");
    assertThrows(SQLException.class, () -> sql("INSERT INTO app_user(id, email, issuer, subject, status) VALUES (2, 'two@test', 'issuer', 'other', 'ACTIVE')"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (2, 1, 'two@test', 'issuer', 'subject', 'ACTIVE')"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (2, 'two', 'Two', 'two.test', 'external', 'ACTIVE', 0)"));
    sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (2, 1, 'two@test', 'other', 'subject', 'ACTIVE')");
  }

  @Test
  void emailIsUniqueOnlyWithinIssuer() throws Exception {
    sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'one', 'One', 'one.test', 'external', 'ACTIVE', 0)");
    sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'one@test', 'issuer', 'subject', 'ACTIVE')");
    sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (2, 1, 'one@test', 'other', 'subject', 'ACTIVE')");
    assertThrows(SQLException.class, () -> sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (3, 1, 'one@test', 'issuer', 'other', 'ACTIVE')"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (3, 1, 'other@test', 'issuer', 'subject', 'ACTIVE')"));
  }

  @Test
  void baselineEnforcesRiskLinkConstraints() throws Exception {
    sql("INSERT INTO device_family(id) VALUES (1)");
    sql("INSERT INTO device_type(id, device_family) VALUES (1, 1), (2, 1)");
    sql("INSERT INTO risk_characteristic(id, code, characteristic) VALUES (1, 'ONE', 'One'), (2, 'TWO', 'Two')");
    sql("INSERT INTO risk_characteristic_device_family VALUES (1, 1)");
    assertThrows(SQLException.class, () -> sql("INSERT INTO risk_characteristic_device_family VALUES (1, 1)"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO risk_characteristic_device_family VALUES (99, 1)"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO risk_characteristic_device_family VALUES (1, 99)"));
    sql("INSERT INTO risk_characteristic_device_type VALUES (1, 1, 'INCLUDE'), (2, 1, 'EXCLUDE')");
    assertThrows(SQLException.class, () -> sql("INSERT INTO risk_characteristic_device_type VALUES (1, 1, 'EXCLUDE')"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO risk_characteristic_device_type VALUES (99, 1, 'INCLUDE')"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO risk_characteristic_device_type VALUES (1, 99, 'INCLUDE')"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO risk_characteristic_device_type VALUES (1, 2, 'OTHER')"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO risk_characteristic_device_type VALUES (1, 2, null)"));
  }

  private void sql(String query) throws SQLException {
    try (Connection connection = source.getConnection(); var statement = connection.createStatement()) {
      statement.execute(query);
    }
  }
}