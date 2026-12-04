package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.Persistence;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.WorkflowRuntimeEventDao;
import nl.saxion.e6.recondition.repository.WorkflowRuntimeInvalidationDao;
import nl.saxion.e6.recondition.repository.WorkflowRuntimeOutcomeDao;
import nl.saxion.e6.recondition.repository.WorkflowRuntimeStateDao;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class WorkflowRuntimePersistencePostgresTest {
  private static final String SNAPSHOT = "{\"formatVersion\":1,\"global\":{\"versionId\":\"v1\",\"content\":\"{}\"},\"organization\":null,\"sections\":[]}";
  @Test
  void migratesLegacyAndProtectsAllWrites() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var db = new PostgresTestDatabase(url)) {
      var source = db.source();
      Flyway.configure().dataSource(source).target("4").load().migrate();
      UUID id = UUID.randomUUID();
      try (var c = source.getConnection(); var s = c.createStatement()) {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (987651, 'one', 'One', 'one.test', 'one', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, email, issuer, subject, status, organization_id) VALUES (987651, 'a@one.test', 'i', 's', 'ACTIVE', 987651)");
        s.execute("INSERT INTO device_family(id) VALUES (987651)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (987651, 987651)");
        s.execute("INSERT INTO device(id, organization_id, identifier, device_type_id) VALUES (987651, 987651, 'serial', 987651)");
        s.execute("INSERT INTO configuration_payload(id, payload, schema_version, checksum, record_version, created_at, created_by) VALUES (987651, '{}', '1', 'runtime-test', 0, now(), 987651)");
        s.execute("INSERT INTO job(id, organization_id, device_id, operator_id, configuration_payload_id, status, cursor, action_revision, created_at) VALUES ('" + id + "', 987651, 987651, 987651, 987651, 'IN_PROGRESS', 'legacy', 3, now())");
      }
      Flyway.configure().dataSource(source).load().migrate();
      try (var c = source.getConnection(); var s = c.createStatement(); var rs = s.executeQuery("SELECT cursor, action_revision, record_version, workflow_write_count FROM job WHERE id = '" + id + "'")) {
        assertTrue(rs.next());
        assertEquals("legacy", rs.getString(1));
        assertEquals(3, rs.getLong(2));
        assertEquals(0, rs.getLong(3));
        assertEquals(0, rs.getLong(4));
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        EntityManager em = factory.createEntityManager();
        try {
          var dao = new JobDao();
          inject(dao, "em", em);
          var writer = writer(em, dao);
          var cursor = new WorkflowCursor("occurrence-1", "rule-1");
          var outcome = new WorkflowOutcome(cursor, WorkflowOutcome.Answer.FAIL);
          var invalidation = new WorkflowInvalidation(List.of(cursor));
          em.getTransaction().begin();
          for (String invalid : List.of("snapshot", "{}", SNAPSHOT + " {}", SNAPSHOT.replace("1,", "\"1\","), SNAPSHOT.replace("1,", "2,"), SNAPSHOT.replace("\"v1\"", "\"\""), "{\"formatVersion\":1,\"sections\":[]}")) {
            assertThrows(IllegalArgumentException.class, () -> writer.write(id, 987651, 0, invalid, WorkflowLifecycle.IN_PROGRESS, cursor, "INVALID", List.of(), invalidation));
          }
          long revision = writer.write(id, 987651, 0, SNAPSHOT, WorkflowLifecycle.IN_PROGRESS, cursor, "ANSWER", List.of(outcome), invalidation);
          em.getTransaction().commit();
          assertEquals(1, revision);
          em.clear();
          em.getTransaction().begin();
          long next = writer.write(id, 987651, revision, SNAPSHOT, WorkflowLifecycle.IN_PROGRESS, cursor, "NOTE", List.of(), new WorkflowInvalidation(List.of()));
          em.getTransaction().commit();
          assertEquals(2, next);
          em.clear();
          em.getTransaction().begin();
          assertEquals(cursor, writer.readState(id, 987651).orElseThrow().cursor());
          var events = writer.readEvents(id, 987651);
          assertEquals(List.of("ANSWER", "NOTE"), events.stream().map(WorkflowRuntimePersistence.Event::type).toList());
          assertTrue(events.getFirst().id() < events.getLast().id());
          assertEquals(List.of(outcome), writer.readEvents(id, 987651).getFirst().outcomes());
          assertEquals(invalidation, writer.readEvents(id, 987651).getFirst().invalidation());
          assertTrue(writer.readState(id, 987652).isEmpty());
          assertThrows(IllegalArgumentException.class, () -> writer.write(id, 987651, next, SNAPSHOT.replace("v1", "v2"), WorkflowLifecycle.IN_PROGRESS, cursor, "CHANGE", List.of(), invalidation));
          em.getTransaction().rollback();
          em.clear();
          em.getTransaction().begin();
          assertThrows(OptimisticLockException.class, () -> writer.write(id, 987651, revision, SNAPSHOT, WorkflowLifecycle.IN_PROGRESS, cursor, "STALE", List.of(), invalidation));
          em.getTransaction().rollback();
          em.clear();
          em.getTransaction().begin();
          assertThrows(Exception.class, () -> writer.write(id, 987651, next, SNAPSHOT, WorkflowLifecycle.ON_HOLD, cursor, "BAD", List.of(outcome, outcome), invalidation));
          em.getTransaction().rollback();
          em.clear();
          em.getTransaction().begin();
          writer.write(id, 987651, next, SNAPSHOT, WorkflowLifecycle.ON_HOLD, cursor, "WINNER", List.of(outcome), invalidation);
          var started = new CountDownLatch(1);
          var backend = new CompletableFuture<Integer>();
          try (var executor = Executors.newSingleThreadExecutor()) {
            var loser = executor.submit(() -> {
              var other = factory.createEntityManager();
              try {
                var otherDao = new JobDao();
                inject(otherDao, "em", other);
                var otherWriter = writer(other, otherDao);
                other.getTransaction().begin();
                backend.complete(((Number) other.createNativeQuery("select pg_backend_pid()").getSingleResult()).intValue());
                started.countDown();
                assertThrows(OptimisticLockException.class, () -> otherWriter.write(id, 987651, next, SNAPSHOT, WorkflowLifecycle.IN_PROGRESS, cursor, "LOSER", List.of(outcome), invalidation));
                other.getTransaction().rollback();
              } finally {
                if (other.getTransaction().isActive()) other.getTransaction().rollback();
                other.close();
              }
              return null;
            });
            assertTrue(started.await(10, TimeUnit.SECONDS));
            try {
              long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
              boolean blocked = false;
              while (!blocked && System.nanoTime() < deadline) {
                try (var c = source.getConnection(); var s = c.createStatement(); var rs = s.executeQuery("SELECT cardinality(pg_blocking_pids(" + backend.get(10, TimeUnit.SECONDS) + ")) > 0")) {
                  rs.next();
                  blocked = rs.getBoolean(1);
                }
                if (!blocked) Thread.sleep(25);
              }
              assertTrue(blocked, "second transaction must wait on a PostgreSQL lock");
              assertThrows(TimeoutException.class, () -> loser.get(500, TimeUnit.MILLISECONDS));
            } finally {
              em.getTransaction().commit();
            }
            loser.get(10, TimeUnit.SECONDS);
          }
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
      try (var c = source.getConnection(); var s = c.createStatement(); var rs = s.executeQuery("SELECT (SELECT count(*) FROM workflow_runtime_event), (SELECT count(*) FROM workflow_runtime_outcome), (SELECT count(*) FROM workflow_runtime_invalidation), (SELECT lifecycle FROM workflow_runtime_state), (SELECT record_version FROM job WHERE id = '" + id + "')")) {
        assertTrue(rs.next());
        assertEquals(3, rs.getInt(1));
        assertEquals(2, rs.getInt(2));
        assertEquals(2, rs.getInt(3));
        assertEquals("ON_HOLD", rs.getString(4));
        assertEquals(3, rs.getLong(5));
      }
      for (String table : List.of("workflow_runtime_event", "workflow_runtime_outcome", "workflow_runtime_invalidation")) {
        for (String action : List.of("UPDATE " + table + " SET job_id = job_id", "DELETE FROM " + table)) {
          try (var c = source.getConnection(); var s = c.createStatement()) {
            assertThrows(java.sql.SQLException.class, () -> s.executeUpdate(action));
          }
        }
      }
    }
  }

  private static WorkflowRuntimePersistence writer(EntityManager em, JobDao jobs) throws Exception {
    var writer = new WorkflowRuntimePersistence();
    inject(writer, "jobs", jobs);
    var states = new WorkflowRuntimeStateDao();
    var events = new WorkflowRuntimeEventDao();
    var outcomes = new WorkflowRuntimeOutcomeDao();
    var invalidations = new WorkflowRuntimeInvalidationDao();
    for (var dao : List.of(states, events, outcomes, invalidations)) inject(dao, "em", em);
    inject(writer, "states", states);
    inject(writer, "events", events);
    inject(writer, "eventOutcomes", outcomes);
    inject(writer, "invalidations", invalidations);
    return writer;
  }

  private static void inject(Object target, String name, Object value) throws Exception {
    var field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}