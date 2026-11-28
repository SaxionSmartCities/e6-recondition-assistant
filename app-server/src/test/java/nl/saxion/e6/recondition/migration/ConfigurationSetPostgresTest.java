package nl.saxion.e6.recondition.migration;

import static nl.saxion.e6.recondition.security.IdentityReconciliationCoordinator.POSTGRES_UNIQUE_CONSTRAINT_VIOLATION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.Persistence;
import jakarta.persistence.RollbackException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import nl.saxion.e6.recondition.domain.ConfigurationSet;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

/** PostgreSQL tests: set TEST_POSTGRES_URL, TEST_POSTGRES_USER and TEST_POSTGRES_PASSWORD. */
class ConfigurationSetPostgresTest {
  private PGSimpleDataSource source;
  private String schema;
  private EntityManagerFactory factory;

  @BeforeEach
  void setUp() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    schema = "config_test_" + UUID.randomUUID().toString().replace("-", "");
    source = new PGSimpleDataSource();
    source.setURL(url);
    source.setUser(System.getenv("TEST_POSTGRES_USER"));
    source.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    try (Connection connection = source.getConnection();
        var statement = connection.createStatement()) {
      statement.execute("CREATE SCHEMA " + schema);
    }
    source.setCurrentSchema(schema);
  }

  @AfterEach
  void tearDown() throws Exception {
    if (factory != null) {
      factory.close();
    }
    if (source != null && schema != null) {
      try (Connection connection = source.getConnection();
          var statement = connection.createStatement()) {
        statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
      }
    }
  }

  private Flyway flyway(String target) {
    var config =
        Flyway.configure()
            .dataSource(source)
            .defaultSchema(schema)
            .locations("classpath:db/migration");
    if (target != null) {
      config.target(target);
    }
    return config.load();
  }

  private void sql(String sql) throws SQLException {
    try (Connection connection = source.getConnection();
        var statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }

  private void fixtures() throws SQLException {
    sql("INSERT INTO device_family(id) VALUES (1)");
    sql("INSERT INTO device_type(id, device_family) VALUES (1, 1), (2, 1)");
    sql(
        "INSERT INTO organization(id, code, display_name, email_domain, managed_id, status,"
            + " record_version) VALUES (1, 'one', 'One', 'one.test', '1', 'ACTIVE', 0), (2, 'two',"
            + " 'Two', 'two.test', '2', 'ACTIVE', 0)");
    sql(
        "INSERT INTO app_user(id, email, issuer, subject, status) VALUES (1, 'user@test', 'issuer',"
            + " 'subject', 'ACTIVE')");
  }

  private void insert(long id, long device, String organization, String scope) throws SQLException {
    sql(
        "INSERT INTO configuration_set(id, device_type_id, organization_id, scope_type,"
            + " display_name, created_at, created_by) VALUES ("
            + id
            + ", "
            + device
            + ", "
            + organization
            + ", '"
            + scope
            + "', 'original', now(), 1)");
  }

  private void openFactory() {
    factory =
        Persistence.createEntityManagerFactory(
            "migration-metadata",
            Map.of(
                "jakarta.persistence.nonJtaDataSource",
                source,
                "hibernate.hbm2ddl.auto",
                "validate"));
  }

  @Test
  void applicabilitySchemaEnforcesTargetsModesAndRelationships() throws Exception {
    flyway("1").migrate();
    fixtures();
    sql(Files.readString(Path.of("src/main/resources/db/migration/V016__configuration_set_applicability.sql")));
    sql("INSERT INTO device_family(id) VALUES (900001), (900002)");
    sql("INSERT INTO device_type(id, device_family) VALUES (900001, 900001)");
    sql("INSERT INTO app_user(id, email, issuer, subject, status) "
        + "VALUES (900001, 'applicability@test', 'issuer', 'applicability', 'ACTIVE')");
    String base = "INSERT INTO configuration_set(id, device_type_id, device_family_id, "
        + "applicability_mode, scope_type, display_name, created_at, created_by) VALUES ";
    sql(base + "(900001, NULL, 900001, NULL, 'GLOBAL', 'family', now(), 900001)");
    sql(base + "(900002, 900001, NULL, 'ALL_EXCEPT', 'GLOBAL', 'type', now(), 900001)");
    sql(base + "(900003, NULL, 900002, 'ONLY_INCLUDED', 'GLOBAL', 'family', now(), 900001)");
    assertThrows(SQLException.class, () -> sql(base + "(900004, NULL, NULL, NULL, 'GLOBAL', 'bad', now(), 900001)"));
    assertThrows(SQLException.class, () -> sql(base + "(900004, 900001, 900001, NULL, 'GLOBAL', 'bad', now(), 900001)"));
    assertThrows(SQLException.class, () -> sql(base + "(900004, NULL, 900001, 'INVALID', 'SITE', 'bad', now(), 900001)"));
    assertThrows(SQLException.class, () -> sql(base + "(900004, NULL, 999999, NULL, 'GLOBAL', 'bad', now(), 900001)"));
    assertThrows(SQLException.class, () -> sql(base + "(900004, NULL, 900001, NULL, 'GLOBAL', 'duplicate', now(), 900001)"));
    sql("INSERT INTO configuration_set_device_type VALUES (900001, 900001)");
    assertThrows(SQLException.class, () -> sql("INSERT INTO configuration_set_device_type VALUES (900001, 900001)"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO configuration_set_device_type VALUES (900001, 999999)"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO configuration_set_device_type VALUES (999999, 900001)"));
  }

  @Test
  void upgradeAndRepeatedMigrationPreserveExistingData() throws Exception {
    flyway("0").migrate();
    fixtures();
    insert(10, 1, "NULL", "GLOBAL");
    assertEquals(1, flyway(null).migrate().migrationsExecuted);
    assertEquals(0, flyway(null).migrate().migrationsExecuted);
    try (Connection connection = source.getConnection();
        var statement = connection.createStatement();
        var result =
            statement.executeQuery(
                "SELECT display_name, record_version FROM configuration_set WHERE id = 10")) {
      assertTrue(result.next());
      assertEquals("original", result.getString(1));
      assertEquals(0, result.getLong(2));
      assertFalse(result.next());
    }
    openFactory();
    EntityManager em = factory.createEntityManager();
    try {
      assertEquals(0, em.find(ConfigurationSet.class, 10L).getVersion());
    } finally {
      em.close();
    }
  }

  @Test
  void globalAndOrganizationIdentitiesAreUnique() throws Exception {
    flyway(null).migrate();
    fixtures();
    insert(10, 1, "NULL", "GLOBAL");
    SQLException global = assertThrows(SQLException.class, () -> insert(11, 1, "NULL", "GLOBAL"));
    assertEquals(POSTGRES_UNIQUE_CONSTRAINT_VIOLATION, global.getSQLState());
    insert(12, 2, "NULL", "GLOBAL");
    insert(13, 1, "1", "ORGANIZATION");
    SQLException org = assertThrows(SQLException.class, () -> insert(14, 1, "1", "ORGANIZATION"));
    assertEquals(POSTGRES_UNIQUE_CONSTRAINT_VIOLATION, org.getSQLState());
    insert(15, 1, "2", "ORGANIZATION");
    insert(16, 2, "1", "ORGANIZATION");
  }

  @Test
  void staleEntityCannotOverwriteCommittedUpdate() throws Exception {
    flyway(null).migrate();
    fixtures();
    insert(10, 1, "NULL", "GLOBAL");
    openFactory();
    EntityManager first = factory.createEntityManager();
    EntityManager stale = factory.createEntityManager();
    try {
      first.getTransaction().begin();
      stale.getTransaction().begin();
      ConfigurationSet a = first.find(ConfigurationSet.class, 10L);
      ConfigurationSet b = stale.find(ConfigurationSet.class, 10L);
      a.setDisplayName("winner");
      first.getTransaction().commit();
      b.setDisplayName("stale");
      RollbackException error =
          assertThrows(RollbackException.class, () -> stale.getTransaction().commit());
      assertInstanceOf(OptimisticLockException.class, error.getCause());
      assertEquals(1, a.getVersion());
    } finally {
      first.close();
      stale.close();
    }
    assertStored("winner", 1);
  }

  @Test
  void simultaneousUpdatesHaveExactlyOneWinner() throws Exception {
    flyway(null).migrate();
    fixtures();
    insert(10, 1, "NULL", "GLOBAL");
    openFactory();
    CountDownLatch loaded = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    try (var executor = Executors.newFixedThreadPool(2)) {
      var first = executor.submit(() -> update("first", loaded, start));
      var second = executor.submit(() -> update("second", loaded, start));
      try {
        assertTrue(loaded.await(20, TimeUnit.SECONDS));
      } finally {
        start.countDown();
      }
      boolean a = first.get(30, TimeUnit.SECONDS);
      boolean b = second.get(30, TimeUnit.SECONDS);
      assertNotEquals(a, b);
      assertStored(a ? "first" : "second", 1);
    }
  }

  private boolean update(String name, CountDownLatch loaded, CountDownLatch start)
      throws Exception {
    EntityManager em = factory.createEntityManager();
    try {
      em.getTransaction().begin();
      ConfigurationSet set = em.find(ConfigurationSet.class, 10L);
      loaded.countDown();
      assertTrue(start.await(20, TimeUnit.SECONDS));
      set.setDisplayName(name);
      try {
        em.getTransaction().commit();
        return true;
      } catch (RollbackException ex) {
        assertInstanceOf(OptimisticLockException.class, ex.getCause());
        return false;
      }
    } finally {
      if (em.getTransaction().isActive()) {
        em.getTransaction().rollback();
      }
      em.close();
    }
  }

  private void assertStored(String name, long version) {
    EntityManager em = factory.createEntityManager();
    try {
      ConfigurationSet result = em.find(ConfigurationSet.class, 10L);
      assertEquals(name, result.getDisplayName());
      assertEquals(version, result.getVersion());
    } finally {
      em.close();
    }
  }
}
