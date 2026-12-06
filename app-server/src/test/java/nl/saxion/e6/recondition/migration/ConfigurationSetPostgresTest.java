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
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.ApplicabilityModeType;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

/** PostgreSQL tests: set TEST_POSTGRES_URL, TEST_POSTGRES_USER and TEST_POSTGRES_PASSWORD. */
class ConfigurationSetPostgresTest {
  private PGSimpleDataSource source;
  private PGSimpleDataSource admin;
  private String database;
  private EntityManagerFactory factory;

  @BeforeEach
  void setUp() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    database = "config_test_" + UUID.randomUUID().toString().replace("-", "");
    admin = new PGSimpleDataSource();
    admin.setURL(url);
    admin.setUser(System.getenv("TEST_POSTGRES_USER"));
    admin.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    try (Connection connection = admin.getConnection();
        var statement = connection.createStatement()) {
      statement.execute("CREATE DATABASE " + database);
    }
    source = new PGSimpleDataSource();
    source.setURL(url);
    source.setUser(System.getenv("TEST_POSTGRES_USER"));
    source.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    source.setDatabaseName(database);
  }

  @AfterEach
  void tearDown() throws Exception {
    if (factory != null) {
      factory.close();
    }
    if (admin != null && database != null) {
      try (Connection connection = admin.getConnection();
          var statement = connection.createStatement()) {
        statement.execute("DROP DATABASE IF EXISTS " + database);
      }
    }
  }

  private Flyway flyway(String target) {
    var config =
        Flyway.configure()
            .dataSource(source)
            .defaultSchema("public")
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
    sql("INSERT INTO device_family(id) VALUES (900000)");
    sql("INSERT INTO device_type(id, device_family) VALUES (900000, 900000), (900001, 900000)");
    sql(
        "INSERT INTO organization(id, code, display_name, email_domain, managed_id, status,"
            + " record_version) VALUES (900000, 'one', 'One', 'one.test', '1', 'ACTIVE', 0), (900001, 'two',"
            + " 'Two', 'two.test', '2', 'ACTIVE', 0)");
    sql(
        "INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (900000, 900000, 'user@test', 'issuer',"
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
            + "', 'original', now(), 900000)");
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
    flyway("0").migrate();
    fixtures();
    sql("INSERT INTO device_family(id) VALUES (900001), (900002)");
    sql("INSERT INTO device_type(id, device_family) VALUES (900002, 900001)");
    String base = "INSERT INTO configuration_set(id, device_type_id, device_family_id, "
        + "scope_type, display_name, created_at, created_by) VALUES ";
    sql(base + "(900001, NULL, 900001, 'GLOBAL', 'family', now(), 900000)");
    sql(base + "(900002, 900002, NULL, 'GLOBAL', 'type', now(), 900000)");
    sql(base + "(900003, NULL, 900002, 'GLOBAL', 'family', now(), 900000)");
    assertThrows(SQLException.class, () -> sql(base + "(900004, NULL, NULL, 'GLOBAL', 'bad', now(), 900000)"));
    assertThrows(SQLException.class, () -> sql(base + "(900004, 900002, 900001, 'GLOBAL', 'bad', now(), 900000)"));
    assertThrows(SQLException.class, () -> sql(base + "(900004, NULL, 999999, 'GLOBAL', 'bad', now(), 900000)"));
    sql(base + "(900004, NULL, 900001, 'GLOBAL', 'second family set', now(), 900000)");
    assertThrows(SQLException.class, () -> sql(base + "(900005, 900002, NULL, 'GLOBAL', 'duplicate type', now(), 900000)"));
    String version = "INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, created_at, created_by, applicability_mode) VALUES ";
    sql(version + "(900001, 900001, 1, 'PUBLISHED', 0, now(), 900000, 'ALL_EXCEPT')");
    assertThrows(SQLException.class, () -> sql(version + "(900002, 900001, 2, 'DRAFT', 0, now(), 900000, 'INVALID')"));
    sql("INSERT INTO configuration_version_device_type VALUES (900001, 900002)");
    assertThrows(SQLException.class, () -> sql("INSERT INTO configuration_version_device_type VALUES (900001, 900002)"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO configuration_version_device_type VALUES (900001, 999999)"));
    assertThrows(SQLException.class, () -> sql("INSERT INTO configuration_version_device_type VALUES (999999, 900002)"));
  }

  @Test
  void applicabilityRoundTripsIndependentlyBetweenVersions() throws Exception {
    flyway(null).migrate();
    fixtures();
    sql("INSERT INTO configuration_set(id, device_family_id, scope_type, display_name, created_at, created_by) VALUES (10, 900000, 'GLOBAL', 'family', now(), 900000)");
    sql("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, created_at, created_by, applicability_mode) VALUES (10, 10, 1, 'PUBLISHED', 0, now(), 900000, 'ALL_EXCEPT'), (11, 10, 2, 'DRAFT', 0, now(), 900000, 'ONLY_INCLUDED')");
    sql("INSERT INTO configuration_version_device_type VALUES (10, 900000), (11, 900001)");
    openFactory();
    EntityManager em = factory.createEntityManager();
    try {
      em.getTransaction().begin();
      var draft = em.find(ConfigurationVersion.class, 11L);
      draft.setApplicabilityMode(ApplicabilityModeType.ONLY_INCLUDED);
      draft.getApplicabilityDeviceTypes().clear();
      em.getTransaction().commit();
      em.clear();
      var published = em.find(ConfigurationVersion.class, 10L);
      draft = em.find(ConfigurationVersion.class, 11L);
      assertEquals(ApplicabilityModeType.ALL_EXCEPT, published.getApplicabilityMode());
      assertEquals(java.util.Set.of(900000L), published.getApplicabilityDeviceTypes().stream().map(DeviceType::getId).collect(java.util.stream.Collectors.toSet()));
      assertEquals(ApplicabilityModeType.ONLY_INCLUDED, draft.getApplicabilityMode());
      assertTrue(draft.getApplicabilityDeviceTypes().isEmpty());
    } finally {
      em.close();
    }
  }

  @Test
  void upgradeAndRepeatedMigrationPreserveExistingData() throws Exception {
    flyway("0").migrate();
    fixtures();
    insert(10, 900000, "NULL", "GLOBAL");
    assertEquals(4, flyway(null).migrate().migrationsExecuted);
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
    insert(10, 900000, "NULL", "GLOBAL");
    SQLException global = assertThrows(SQLException.class, () -> insert(11, 900000, "NULL", "GLOBAL"));
    assertEquals(POSTGRES_UNIQUE_CONSTRAINT_VIOLATION, global.getSQLState());
    insert(12, 900001, "NULL", "GLOBAL");
    insert(13, 900000, "900000", "ORGANIZATION");
    SQLException org = assertThrows(SQLException.class, () -> insert(14, 900000, "900000", "ORGANIZATION"));
    assertEquals(POSTGRES_UNIQUE_CONSTRAINT_VIOLATION, org.getSQLState());
    insert(15, 900000, "900001", "ORGANIZATION");
    insert(16, 900001, "900000", "ORGANIZATION");
  }

  @Test
  void staleEntityCannotOverwriteCommittedUpdate() throws Exception {
    flyway(null).migrate();
    fixtures();
    insert(10, 900000, "NULL", "GLOBAL");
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
    insert(10, 900000, "NULL", "GLOBAL");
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
