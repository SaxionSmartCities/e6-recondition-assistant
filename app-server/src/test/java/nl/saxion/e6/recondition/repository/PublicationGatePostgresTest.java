package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class PublicationGatePostgresTest {
  @Test
  void publisherCommitPrecedesWaitingSnapshotSelection() throws Exception {
    exercise(true);
  }

  @Test
  void snapshotSelectionPrecedesWaitingPublisherCommit() throws Exception {
    exercise(false);
  }

  @Test
  void draftEditAndSelectionSerializeInBothOrders() throws Exception {
    exerciseDraft(false, true);
    exerciseDraft(false, false);
  }

  @Test
  void draftCreationAndSelectionSerializeInBothOrders() throws Exception {
    exerciseDraft(true, true);
    exerciseDraft(true, false);
  }

  private void exerciseDraft(boolean create, boolean writerFirst) throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      var source = database.source();
      Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
      database.clearSeedData();
      try (var connection = source.getConnection(); var statement = connection.createStatement()) {
        statement.execute("INSERT INTO device_family(id) VALUES (1)");
        statement.execute("INSERT INTO device_type(id, device_family) VALUES (1, 1)");
        statement.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
        statement.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE')");
        statement.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, display_name, created_at, created_by) VALUES (1, 1, 'GLOBAL', 'test', now(), 1)");
        if (!create) statement.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, created_at, created_by, change_summary) VALUES (2, 1, 1, 'DRAFT', 0, now(), 1, 'before')");
      }
      try (EntityManagerFactory factory = Persistence.createEntityManagerFactory(
              "migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
          var executor = Executors.newSingleThreadExecutor()) {
        EntityManager first = factory.createEntityManager();
        try {
          first.getTransaction().begin();
          var firstDao = dao(first);
          firstDao.lockPublicationGate();
          if (writerFirst) writeDraft(first, firstDao, create);
          else assertEquals(create ? List.of() : List.of("before"), selectDraft(first, firstDao));
          int firstPid = pid(first);
          var waitingPid = new CompletableFuture<Integer>();
          var waiting = executor.submit(() -> {
            EntityManager second = factory.createEntityManager();
            try {
              second.getTransaction().begin();
              var secondDao = dao(second);
              waitingPid.complete(pid(second));
              secondDao.lockPublicationGate();
              List<String> selected;
              if (writerFirst) selected = selectDraft(second, secondDao);
              else {
                writeDraft(second, secondDao, create);
                selected = List.of();
              }
              second.getTransaction().commit();
              return selected;
            } finally {
              if (second.getTransaction().isActive()) second.getTransaction().rollback();
              second.close();
            }
          });
          try {
            assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), firstPid);
            assertTrue(!waiting.isDone());
          } finally {
            first.getTransaction().commit();
          }
          assertEquals(writerFirst ? List.of("after") : List.of(), waiting.get(10, TimeUnit.SECONDS));
          first.clear();
          first.getTransaction().begin();
          firstDao.lockPublicationGate();
          assertEquals(List.of("after"), selectDraft(first, firstDao));
          first.getTransaction().commit();
        } finally {
          if (first.getTransaction().isActive()) first.getTransaction().rollback();
          first.close();
        }
      }
    }
  }

  private static void writeDraft(EntityManager em, ConfigurationVersionDao dao, boolean create) {
    if (create) {
      em.createNativeQuery("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, created_at, created_by, change_summary) VALUES (2, 1, 1, 'DRAFT', 0, now(), 1, 'after')").executeUpdate();
    } else {
      dao.findForUpdate(2L).orElseThrow().setChangeSummary("after");
      dao.flush();
    }
  }

  private static List<String> selectDraft(EntityManager em, ConfigurationVersionDao dao) {
    var type = em.find(DeviceType.class, 1L);
    assertEquals("Configuration selection is temporarily unavailable", assertThrows(IllegalStateException.class,
        () -> dao.findDrafts(type, null, ConfigSetScopeType.GLOBAL)).getMessage());
    return dao.listBySet(1L).stream().filter(v -> v.getStatus() == ConfigVersionStateType.DRAFT)
        .map(ConfigurationVersion::getChangeSummary).toList();
  }

  private void exercise(boolean publisherFirst) throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      var source = database.source();
      Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
      database.clearSeedData();
      try (var connection = source.getConnection(); var statement = connection.createStatement()) {
        statement.execute("INSERT INTO device_family(id) VALUES (1)");
        statement.execute("INSERT INTO device_type(id, device_family) VALUES (1, 1)");
        statement.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
        statement.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE')");
        statement.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, display_name, created_at, created_by) VALUES (1, 1, 'GLOBAL', 'test', now(), 1)");
        statement.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, now(), 1), (2, 1, 2, 'DRAFT', 0, now(), 1)");
      }
      try (EntityManagerFactory factory = Persistence.createEntityManagerFactory(
              "migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
          var executor = Executors.newSingleThreadExecutor()) {
        EntityManager first = factory.createEntityManager();
        try {
          first.getTransaction().begin();
          var firstDao = dao(first);
          firstDao.lockPublicationGate();
          if (publisherFirst) {
            publish(firstDao);
          } else {
            assertEquals(List.of(1L), select(first, firstDao));
          }
          int firstPid = pid(first);
          var waitingPid = new CompletableFuture<Integer>();
          var waiting = executor.submit(() -> {
            EntityManager second = factory.createEntityManager();
            try {
              second.getTransaction().begin();
              var secondDao = dao(second);
              waitingPid.complete(pid(second));
              secondDao.lockPublicationGate();
              List<Long> selected;
              if (publisherFirst) {
                selected = select(second, secondDao);
              } else {
                publish(secondDao);
                selected = List.of();
              }
              second.getTransaction().commit();
              return selected;
            } finally {
              if (second.getTransaction().isActive()) second.getTransaction().rollback();
              second.close();
            }
          });
          try {
            assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), firstPid);
            assertTrue(!waiting.isDone(), "waiting transaction must not pass the publication gate");
          } finally {
            first.getTransaction().commit();
          }
          assertEquals(publisherFirst ? List.of(2L) : List.of(), waiting.get(10, TimeUnit.SECONDS));
          first.clear();
          first.getTransaction().begin();
          firstDao.lockPublicationGate();
          assertEquals(List.of(2L), select(first, firstDao));
          first.getTransaction().commit();
        } finally {
          if (first.getTransaction().isActive()) first.getTransaction().rollback();
          first.close();
        }
      }
    }
  }

  private static void publish(ConfigurationVersionDao dao) {
    var candidate = dao.findForUpdate(2L).orElseThrow();
    for (var previous : dao.publishedBySet(1L)) {
      previous.setStatus(ConfigVersionStateType.RETIRED);
    }
    dao.flush();
    candidate.setStatus(ConfigVersionStateType.PUBLISHED);
    candidate.setPublishedAt(Instant.now());
    dao.flush();
  }

  private static List<Long> select(EntityManager em, ConfigurationVersionDao dao) {
    var type = em.find(DeviceType.class, 1L);
    assertEquals("Configuration selection is temporarily unavailable", assertThrows(IllegalStateException.class,
        () -> dao.findPublished(type, null, ConfigSetScopeType.GLOBAL)).getMessage());
    return dao.publishedBySet(1L).stream().map(ConfigurationVersion::getId).toList();
  }

  private static ConfigurationVersionDao dao(EntityManager em) throws Exception {
    var dao = new ConfigurationVersionDao();
    var field = ConfigurationVersionDao.class.getDeclaredField("em");
    field.setAccessible(true);
    field.set(dao, em);
    return dao;
  }

  private static int pid(EntityManager em) {
    return ((Number) em.createNativeQuery("select pg_backend_pid()").getSingleResult()).intValue();
  }

  private static void assertBlockedBy(DataSource source, int waitingPid, int blockerPid)
      throws Exception {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (System.nanoTime() < deadline) {
      try (var connection = source.getConnection();
          var statement = connection.prepareStatement("select ? = any(pg_blocking_pids(?))")) {
        statement.setInt(1, blockerPid);
        statement.setInt(2, waitingPid);
        try (var result = statement.executeQuery()) {
          result.next();
          if (result.getBoolean(1)) return;
        }
      }
      Thread.sleep(25);
    }
    throw new AssertionError("waiting transaction was not blocked by the gate holder");
  }
}
