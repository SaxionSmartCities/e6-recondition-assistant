package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Persistence;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobAttempt;
import nl.saxion.e6.recondition.domain.entity.JobEscalationHistory;
import nl.saxion.e6.recondition.domain.entity.JobIdempotencyResult;
import nl.saxion.e6.recondition.domain.entity.JobStep;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowEvent;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowRuleAnswer;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.StagedWorkflowEvidence;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceAssociation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

class JobPersistencePostgresTest {
  @Test
  void persistsScopedJobsAndImmutableHistory() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    PGSimpleDataSource admin = new PGSimpleDataSource();
    admin.setURL(url);
    admin.setUser(System.getenv("TEST_POSTGRES_USER"));
    admin.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    String database = "job_test_" + UUID.randomUUID().toString().replace("-", "");
    try (Connection connection = admin.getConnection(); var statement = connection.createStatement()) {
      statement.execute("CREATE DATABASE " + database);
    }
    PGSimpleDataSource source = new PGSimpleDataSource();
    source.setURL(url);
    source.setUser(System.getenv("TEST_POSTGRES_USER"));
    source.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    source.setDatabaseName(database);
    try {
      Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
      try (Connection c = source.getConnection(); var s = c.createStatement()) {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (987651, 'one', 'One', 'one.test', 'one', 'ACTIVE', 0), (987652, 'two', 'Two', 'two.test', 'two', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, email, issuer, subject, status, organization_id) VALUES (987651, 'a@one.test', 'i', 's', 'ACTIVE', 987651), (987652, 'b@one.test', 'i', 's2', 'ACTIVE', 987651)");
        s.execute("INSERT INTO file_descriptor(id, owned_by, filename, file_size, system_file, temp_file, created_at, created_by) VALUES (987651, 987651, 'photo.jpg', 10, false, false, now(), 987651)");
        s.execute("INSERT INTO device_family(id) VALUES (987651)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (987651, 987651), (987652, 987651)");
        s.execute("INSERT INTO configuration_payload(id, payload, schema_version, checksum, record_version, created_at, created_by) VALUES (987651, '{}', '1', 'job-test', 0, now(), 987651)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        EntityManager em = factory.createEntityManager();
        try {
          DeviceDao devices = inject(new DeviceDao(), em);
          JobDao jobs = inject(new JobDao(), em);
          JobHistoryDao history = inject(new JobHistoryDao(), em);
          em.getTransaction().begin();
          long rolledBackId = jobs.allocateId();
          assertTrue(rolledBackId > 0);
          em.getTransaction().rollback();
          em.getTransaction().begin();
          long id = jobs.allocateId();
          assertTrue(id > rolledBackId);
          Device device = devices.register(987651, "serial", 987651);
          assertEquals(device.getId(), devices.register(987651, "serial", 987651).getId());
          assertThrows(IllegalArgumentException.class, () -> devices.register(987651, "serial", 987652));
          assertNotEquals(device.getId(), devices.register(987652, "serial", 987652).getId());
          Job job = jobs.save(new Job(id, em.getReference(Organization.class, 987651L), device,
              em.getReference(User.class, 987651L), em.getReference(ConfigurationPayload.class, 987651L),
              JobStatus.IN_PROGRESS, OffsetDateTime.now()));
          job.setCurrentAction("{\"step\":1}");
          JobStep step = new JobStep(id, "inspection", 0, "{}");
          history.saveStep(step);
          history.appendAttempt(new JobAttempt(step.getId(), 1, "{}", "note", "[]", "pass", 987651, OffsetDateTime.now()));
          history.appendEscalation(new JobEscalationHistory(id, "opened", "{}", 987651, OffsetDateTime.now()));
          history.saveResult(new JobIdempotencyResult(id, "key", "hash", "response"));
          em.getTransaction().commit();
          var evidence = inject(new StagedWorkflowEvidenceDao(), em);
          var evidenceId = UUID.randomUUID();
          var entry = new StagedWorkflowEvidenceDao.Entry(evidenceId, 987651, 987651, "token", null,
              EvidenceContext.INTAKE, "image/jpeg", "hash", null, null, null);
          em.getTransaction().begin();
          assertTrue(evidence.reserve(entry));
          var executor = Executors.newSingleThreadExecutor();
          var started = new CountDownLatch(1);
          try {
            var retry = executor.submit(() -> {
              var other = factory.createEntityManager();
              try {
                other.getTransaction().begin();
                var dao = inject(new StagedWorkflowEvidenceDao(), other);
                started.countDown();
                boolean reserved = dao.reserve(entry);
                var found = dao.find(evidenceId);
                other.getTransaction().commit();
                return Map.entry(reserved, found);
              } finally {
                if (other.getTransaction().isActive()) other.getTransaction().rollback();
                other.close();
              }
            });
            assertTrue(started.await(10, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> retry.get(300, TimeUnit.MILLISECONDS));
            em.getTransaction().commit();
            var replay = retry.get(10, TimeUnit.SECONDS);
            assertEquals(false, replay.getKey());
            assertEquals(entry, replay.getValue());
          } finally {
            executor.shutdownNow();
          }
          em.clear();
          em.getTransaction().begin();
          assertEquals(entry, evidence.find(evidenceId));
          assertEquals(false, evidence.reserve(entry));
          var jobEvidenceId = UUID.randomUUID();
          var jobEntry = new StagedWorkflowEvidenceDao.Entry(jobEvidenceId, 987651, 987651, null, id,
              EvidenceContext.DEFECT, "image/jpeg", "hash", null, 0L, null);
          assertTrue(evidence.reserve(jobEntry));
          evidence.complete(jobEvidenceId, 987651, 1L);
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          assertEquals(new StagedWorkflowEvidenceDao.Entry(jobEvidenceId, 987651, 987651, null, id,
              EvidenceContext.DEFECT, "image/jpeg", "hash", 987651L, 0L, 1L), evidence.find(jobEvidenceId));
          var event = new JobWorkflowEvent(em.getReference(Job.class, id), "ANSWER");
          em.persist(event);
          em.persist(new JobWorkflowRuleAnswer(event.getId(), id,
              new WorkflowOutcome(new WorkflowCursor("occurrence", "rule"), WorkflowOutcome.Answer.FAIL)));
          em.flush();
          em.persist(new WorkflowEvidenceAssociation(em.getReference(StagedWorkflowEvidence.class, jobEvidenceId),
              em.getReference(Job.class, id), event, EvidenceContext.DEFECT, "occurrence", "rule", null));
          assertTrue(jobs.find(id, 987652).isEmpty());
          Job loaded = jobs.lock(id, 987651).orElseThrow();
          assertEquals(987651L, loaded.getOrganization().getId());
          assertEquals(device.getId(), loaded.getDevice().getId());
          assertEquals(987651L, loaded.getOperator().getId());
          assertEquals(987651L, loaded.getConfigurationPayload().getId());
          assertEquals(JobStatus.IN_PROGRESS, loaded.getStatus());
          assertEquals("{\"step\":1}", jobs.find(id, 987651).orElseThrow().getCurrentAction());
          assertEquals("note", history.attempts(history.steps(id).getFirst().getId()).getFirst().getNotes());
          assertEquals("opened", history.escalations(id).getFirst().getEventType());
          assertEquals("response", history.result(id, "key").orElseThrow().getResponse());
          loaded.setOperator(em.getReference(User.class, 987652L));
          em.getTransaction().commit();
          em.clear();
          assertEquals(987652L, jobs.find(id, 987651).orElseThrow().getOperator().getId());
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
      try (Connection c = source.getConnection(); var s = c.createStatement()) {
        try (var rows = s.executeQuery("SELECT count(*) FROM workflow_evidence_association")) {
          assertTrue(rows.next());
          assertEquals(1, rows.getInt(1));
        }
        assertEquals("23503", assertThrows(SQLException.class, () -> s.executeUpdate(
            "INSERT INTO job(id, organization_id, device_id, operator_id, configuration_payload_id, status, action_revision, created_at) "
                + "SELECT nextval('job_id_seq'), 987652, device_id, operator_id, configuration_payload_id, 'IN_PROGRESS', 0, now() FROM job LIMIT 1"))
            .getSQLState());
        assertEquals("23514", assertThrows(SQLException.class, () -> s.executeUpdate(
            "UPDATE job SET status = 'INVALID_STATUS' WHERE id = (SELECT id FROM job LIMIT 1)"))
            .getSQLState());
        try (var rows = s.executeQuery("SELECT organization_id, device_id, operator_id, configuration_payload_id FROM job")) {
          assertTrue(rows.next());
          assertEquals(987651, rows.getLong(1));
          assertTrue(rows.getLong(2) > 0);
          assertEquals(987652, rows.getLong(3));
          assertEquals(987651, rows.getLong(4));
        }
        assertEquals("P0001", assertThrows(SQLException.class, () -> s.executeUpdate("DELETE FROM workflow_evidence_association")).getSQLState());
        assertEquals("P0001", assertThrows(SQLException.class, () -> s.executeUpdate("DELETE FROM job_attempt")).getSQLState());
        assertEquals("P0001", assertThrows(SQLException.class, () -> s.executeUpdate("DELETE FROM job_escalation_history")).getSQLState());
        assertEquals("P0001", assertThrows(SQLException.class, () -> s.executeUpdate("DELETE FROM job_idempotency_result")).getSQLState());
      }
    } finally {
      try (Connection connection = admin.getConnection(); var statement = connection.createStatement()) {
        statement.execute("DROP DATABASE " + database);
      }
    }
  }

  private static <T> T inject(T dao, EntityManager em) throws Exception {
    var field = dao.getClass().getDeclaredField("em");
    field.setAccessible(true);
    field.set(dao, em);
    return dao;
  }
}