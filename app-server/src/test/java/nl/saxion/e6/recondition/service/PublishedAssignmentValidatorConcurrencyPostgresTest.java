package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Persistence;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/** Test-only simulations; production family publication is not exercised here. */
class PublishedAssignmentValidatorConcurrencyPostgresTest {
  @Test
  void committedSimulationStillRejectsWaitingCandidate() throws Exception {
    exercise(true);
  }

  @Test
  void rolledBackSimulationReleasesGateButWaitingCandidateIsRejected() throws Exception {
    exercise(false);
  }

  private void exercise(boolean commitFirst) throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      var source = database.source();
      Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
      database.clearSeedData();
      try (var connection = source.getConnection(); var s = connection.createStatement()) {
        s.execute("INSERT INTO device_family(id, standard) VALUES (1, true)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (1, 1)");
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE')");
        s.execute("INSERT INTO configuration_set(id, device_family_id, scope_type, display_name, created_at, created_by) VALUES (1, 1, 'GLOBAL', 'one', now(), 1)");
        s.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, display_name, created_at, created_by) VALUES (2, 1, 'GLOBAL', 'two', now(), 1)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (1, 1, 1, 'DRAFT', 0, '1.0.0', false, false, now(), 1), (2, 2, 1, 'DRAFT', 0, '1.0.0', false, false, now(), 1)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
          var executor = Executors.newSingleThreadExecutor()) {
        var first = factory.createEntityManager();
        try {
          first.getTransaction().begin();
          var firstValidator = validator(first);
          firstValidator.versions.lockPublicationGate();
          assertEquals("Published assignment validation is temporarily unavailable", assertThrows(IllegalStateException.class,
              () -> firstValidator.validateReplacement(first.find(ConfigurationVersion.class, 1L))).getMessage());
          // Test-only write to verify commit/rollback visibility under the lock.
          simulatePublication(first, 1L);
          int blocker = pid(first);
          var waitingPid = new CompletableFuture<Integer>();
          var waiting = executor.submit(() -> {
            var second = factory.createEntityManager();
            try {
              second.getTransaction().begin();
              var secondValidator = validator(second);
              waitingPid.complete(pid(second));
              secondValidator.versions.lockPublicationGate();
              var candidate = second.find(ConfigurationVersion.class, 2L);
              assertEquals(commitFirst ? "PUBLISHED" : "DRAFT",
                  second.find(ConfigurationVersion.class, 1L).getStatus().name());
              var error = assertThrows(IllegalStateException.class,
                  () -> secondValidator.validateReplacement(candidate));
              assertEquals("Published assignment validation is temporarily unavailable", error.getMessage());
              assertEquals("DRAFT", candidate.getStatus().name());
              second.getTransaction().commit();
              return null;
            } finally {
              if (second.getTransaction().isActive()) second.getTransaction().rollback();
              second.close();
            }
          });
          assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker);
          assertFalse(waiting.isDone(), "second simulation must wait at the publication gate");
          if (commitFirst) first.getTransaction().commit();
          else first.getTransaction().rollback();
          waiting.get(10, TimeUnit.SECONDS);
          try (var connection = source.getConnection(); var s = connection.createStatement();
              var rows = s.executeQuery("SELECT id, status FROM configuration_version ORDER BY id")) {
            assertTrue(rows.next());
            assertEquals(1L, rows.getLong(1));
            assertEquals(commitFirst ? "PUBLISHED" : "DRAFT", rows.getString(2));
            assertTrue(rows.next());
            assertEquals(2L, rows.getLong(1));
            assertEquals("DRAFT", rows.getString(2));
            assertFalse(rows.next());
          }
        } finally {
          if (first.getTransaction().isActive()) first.getTransaction().rollback();
          first.close();
        }
      }
    }
  }

  private static void simulatePublication(EntityManager em, long id) {
    em.createNativeQuery("UPDATE configuration_version SET status = 'PUBLISHED', published_at = now() WHERE id = :id")
        .setParameter("id", id).executeUpdate();
  }

  private static PublishedAssignmentValidator validator(EntityManager em) throws Exception {
    var validator = new PublishedAssignmentValidator();
    validator.versions = inject(new ConfigurationVersionDao(), em);
    validator.types = inject(new DeviceTypeDao(), em);
    return validator;
  }

  private static <T> T inject(T dao, EntityManager em) throws Exception {
    var field = dao.getClass().getDeclaredField("em");
    field.setAccessible(true);
    field.set(dao, em);
    return dao;
  }

  private static int pid(EntityManager em) {
    return ((Number) em.createNativeQuery("select pg_backend_pid()").getSingleResult()).intValue();
  }

  private static void assertBlockedBy(DataSource source, int waiting, int blocker) throws Exception {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (System.nanoTime() < deadline) {
      try (var c = source.getConnection();
          var s = c.prepareStatement("select ? = any(pg_blocking_pids(?))")) {
        s.setInt(1, blocker);
        s.setInt(2, waiting);
        try (var rows = s.executeQuery()) {
          rows.next();
          if (rows.getBoolean(1)) return;
        }
      }
      Thread.sleep(25);
    }
    throw new AssertionError("waiting simulation was not blocked by the publication gate holder");
  }
}
