package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Persistence;
import java.sql.Connection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import nl.saxion.e6.recondition.domain.ConfigurationSet;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

class ConfigurationVersionPostgresTest {
  @Test
  void concurrentNumberingSerializesOnParentSet() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    var source = new PGSimpleDataSource();
    source.setURL(url);
    source.setUser(System.getenv("TEST_POSTGRES_USER"));
    source.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    String schema = "draft_test_" + UUID.randomUUID().toString().replace("-", "");
    try (Connection connection = source.getConnection(); var statement = connection.createStatement()) {
      statement.execute("CREATE SCHEMA " + schema);
    }
    source.setCurrentSchema(schema);
    try {
      Flyway.configure().dataSource(source).defaultSchema(schema).locations("classpath:db/migration").load().migrate();
      try (Connection connection = source.getConnection(); var statement = connection.createStatement()) {
        statement.execute("INSERT INTO device_family(id) VALUES (1)");
        statement.execute("INSERT INTO device_type(id, device_family) VALUES (1, 1)");
        statement.execute("INSERT INTO app_user(id, email, issuer, subject, status) VALUES (1, 'a@b', 'i', 's', 'ACTIVE')");
        statement.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, display_name, created_at, created_by) VALUES (1, 1, 'GLOBAL', 'test', now(), 1)");
      }
      EntityManagerFactory factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source, "hibernate.hbm2ddl.auto", "validate"));
      try (factory; var executor = Executors.newFixedThreadPool(2)) {
        CountDownLatch start = new CountDownLatch(1);
        var first = executor.submit(() -> create(factory, start));
        var second = executor.submit(() -> create(factory, start));
        start.countDown();
        assertEquals(Set.of(1, 2), Set.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)));
      }
    } finally {
      try (Connection connection = source.getConnection(); var statement = connection.createStatement()) {
        statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
      }
    }
  }

  private int create(EntityManagerFactory factory, CountDownLatch start) throws Exception {
    EntityManager em = factory.createEntityManager();
    try {
      em.getTransaction().begin();
      assertTrue(start.await(20, TimeUnit.SECONDS));
      em.find(ConfigurationSet.class, 1L, LockModeType.PESSIMISTIC_WRITE);
      ConfigurationVersionDao dao = new ConfigurationVersionDao();
      var field = ConfigurationVersionDao.class.getDeclaredField("em");
      field.setAccessible(true);
      field.set(dao, em);
      int number = dao.nextVersionNumber(1L);
      em.createNativeQuery("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, created_at, created_by) VALUES (nextval('configuration_version_id_seq'), 1, :number, 'DRAFT', 0, now(), 1)")
          .setParameter("number", number).executeUpdate();
      em.getTransaction().commit();
      return number;
    } finally {
      if (em.getTransaction().isActive()) em.getTransaction().rollback();
      em.close();
    }
  }
}