package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import java.sql.Connection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import nl.saxion.e6.recondition.domain.*;
import nl.saxion.e6.recondition.domain.entity.*;
import nl.saxion.e6.recondition.repository.*;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.slf4j.Logger;
import nl.saxion.e6.recondition.domain.workflow.EscalationResolution;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.workflow.StepAction;
import nl.saxion.e6.recondition.domain.workflow.StepSubmission;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;

/** Real PostgreSQL repositories with caller-managed transactions, not a CDI container. */
class JobServicePostgresIntegrationTest {
  private static final String CONFIG = """
      {"workflowConfig":{"configurationVersionId":1,"schemaVersion":"1",
        "sections":[{"sectionKey":"inspection","displayName":"Inspection",
        "ruleType":"INSPECTION_POINT","rules":[{"ruleKey":"check","ruleType":"INSPECTION_POINT",
        "displayName":"Check","description":"","lockJobOnUnacceptableOutcome":true,"fixable":null,"correctiveAction":null,"photoRequired":null}]}]},
       "sourceConfigurations":[{"versionId":1,"versionNumber":1,"setId":2,"displayName":"Base","scope":"GLOBAL"}]}
      """;

  @Test
  void initializationRollbackRestartAndConcurrentIdempotency() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    PGSimpleDataSource admin = source(url);
    String database = "service_test_" + UUID.randomUUID().toString().replace("-", "");
    try (Connection c = admin.getConnection(); var s = c.createStatement()) {
      s.execute("CREATE DATABASE " + database);
    }
    PGSimpleDataSource source = source(url);
    source.setDatabaseName(database);
    try {
      Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
      try (Connection c = source.getConnection(); var s = c.createStatement()) {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (987651, 'one', 'One', 'one.test', 'one', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, email, issuer, subject, status, organization_id) VALUES (987651, 'a@one.test', 'i', 's', 'ACTIVE', 987651)");
        s.execute("INSERT INTO device_family(id) VALUES (987651)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (987651, 987651)");
      }
      try (EntityManagerFactory factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        EntityManager em = factory.createEntityManager();
        try {
          em.getTransaction().begin();
          long payloadId = ((Number) em.createNativeQuery(
              "insert into configuration_payload(payload, schema_version, checksum, record_version, created_at, created_by) values (:payload, '1', :checksum, 0, now(), 987651) returning id")
              .setParameter("payload", CONFIG).setParameter("checksum", UUID.randomUUID().toString()).getSingleResult()).longValue();
          em.getTransaction().commit();
          var failing = service(em, true);
          em.getTransaction().begin();
          assertThrows(IllegalStateException.class, () -> failing.startJob(987651L, "rolled-back", null));
          em.getTransaction().rollback();
          assertEquals(1, count(source, "configuration_payload"));
          assertEquals(0, count(source, "device"));
          assertEquals(0, count(source, "job"));
          assertEquals(0, count(source, "job_audit_event"));

          em.getTransaction().begin();
          StepAction initial = service(em, false).startJob(987651L, "serial", null);
          em.getTransaction().commit();
          assertEquals(1, count(source, "configuration_payload"));
          assertEquals(1, count(source, "job"));
          assertEquals(1, count(source, "job_audit_event"));
          em.close();

          EntityManager restarted = factory.createEntityManager();
          try {
            restarted.getTransaction().begin();
            assertEquals(initial, service(restarted, false).getCurrentStepAction(initial.jobId()));
            restarted.getTransaction().commit();
          } finally { restarted.close(); }

          var submission = new StepSubmission("inspection", 987651L, Map.of("check", true), null, null, initial.actionRevision());
          var gate = new CountDownLatch(1);
          EntityManager lockHolder = factory.createEntityManager();
          var pool = Executors.newFixedThreadPool(2);
          try {
            lockHolder.getTransaction().begin();
            inject(new JobDao(), "em", lockHolder).lock(UUID.fromString(initial.jobId())).orElseThrow();
            var one = pool.submit(() -> submit(factory, gate, initial.jobId(), submission));
            var two = pool.submit(() -> submit(factory, gate, initial.jobId(), submission));
            gate.countDown();
            assertThrows(TimeoutException.class, () -> one.get(1, TimeUnit.SECONDS));
            lockHolder.getTransaction().commit();
            StepAction result = one.get(30, TimeUnit.SECONDS);
            assertEquals(result, two.get(30, TimeUnit.SECONDS));
            assertEquals(JobStatus.COMPLETED, result.status());
          } finally {
            if (lockHolder.getTransaction().isActive()) lockHolder.getTransaction().rollback();
            lockHolder.close();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
          }
          assertEquals(1, count(source, "job_step"));
          assertEquals(1, count(source, "job_attempt"));
          assertEquals(1, count(source, "job_idempotency_result"));
          assertEquals(2, count(source, "job_audit_event"));
          runtimeCreationBlocksLegacyReplay(factory, initial.jobId(), submission);
          EntityManager escalation = factory.createEntityManager();
          String escalatedId;
          try {
            escalation.getTransaction().begin();
            StepAction action = service(escalation, false).startJob(987651L, "escalated", null);
            escalatedId = action.jobId();
            StepAction blocked = service(escalation, false).submitStepAction(escalatedId, "failure",
                new StepSubmission("inspection", 987651L, Map.of("check", false), null, null, action.actionRevision()));
            assertEquals(JobStatus.AWAITING_SUPERVISOR, blocked.status());
            escalation.getTransaction().commit();
          } finally {
            if (escalation.getTransaction().isActive()) escalation.getTransaction().rollback();
            escalation.close();
          }
          var resolutionGate = new CountDownLatch(1);
          EntityManager resolutionLock = factory.createEntityManager();
          var resolvers = Executors.newFixedThreadPool(2);
          try {
            resolutionLock.getTransaction().begin();
            inject(new JobDao(), "em", resolutionLock).lock(UUID.fromString(escalatedId)).orElseThrow();
            var first = resolvers.submit(() -> resolve(factory, resolutionGate, escalatedId));
            var second = resolvers.submit(() -> resolve(factory, resolutionGate, escalatedId));
            resolutionGate.countDown();
            assertThrows(TimeoutException.class, () -> first.get(1, TimeUnit.SECONDS));
            resolutionLock.getTransaction().commit();
            assertEquals(Set.of(200, 409), Set.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)));
          } finally {
            if (resolutionLock.getTransaction().isActive()) resolutionLock.getTransaction().rollback();
            resolutionLock.close();
            resolvers.shutdownNow();
            assertTrue(resolvers.awaitTermination(30, TimeUnit.SECONDS));
          }
          assertEquals(2, count(source, "job_escalation_history"));
          assertEquals(2, count(source, "job_idempotency_result"));
          assertEquals(5, count(source, "job_audit_event"));
          EntityManager conflict = factory.createEntityManager();
          try {
            conflict.getTransaction().begin();
            var changed = new StepSubmission("inspection", 987651L, Map.of("check", false), null, null, initial.actionRevision());
            var error = assertThrows(jakarta.ws.rs.ClientErrorException.class,
                () -> service(conflict, false).submitStepAction(initial.jobId(), "same-key", changed));
            assertEquals(409, error.getResponse().getStatus());
            conflict.getTransaction().rollback();
          } finally { conflict.close(); }
          assertEquals(2, count(source, "job_attempt"));
        } finally {
          if (em.isOpen()) {
            if (em.getTransaction().isActive()) em.getTransaction().rollback();
            em.close();
          }
        }
      }
    } finally {
      try (Connection c = admin.getConnection(); var s = c.createStatement()) {
        s.execute("DROP DATABASE " + database);
      }
    }
  }

  private static StepAction submit(EntityManagerFactory factory, CountDownLatch gate, String id, StepSubmission submission) throws Exception {
    EntityManager em = factory.createEntityManager();
    try {
      var service = service(em, false);
      gate.await();
      em.getTransaction().begin();
      StepAction result = service.submitStepAction(id, "same-key", submission);
      em.getTransaction().commit();
      return result;
    } finally {
      if (em.getTransaction().isActive()) em.getTransaction().rollback();
      em.close();
    }
  }

  private static void runtimeCreationBlocksLegacyReplay(EntityManagerFactory factory, String id,
      StepSubmission submission) throws Exception {
    var holder = factory.createEntityManager();
    var pool = Executors.newSingleThreadExecutor();
    var started = new CountDownLatch(1);
    try {
      holder.getTransaction().begin();
      inject(new JobDao(), "em", holder).lock(UUID.fromString(id)).orElseThrow();
      holder.createNativeQuery("insert into workflow_runtime_state (job_id, snapshot, lifecycle) values (:job, '{}', 'IN_PROGRESS')")
          .setParameter("job", UUID.fromString(id)).executeUpdate();
      var result = pool.submit(() -> {
        var em = factory.createEntityManager();
        try {
          var legacy = service(em, false);
          em.getTransaction().begin();
          started.countDown();
          var error = assertThrows(jakarta.ws.rs.ClientErrorException.class,
              () -> legacy.submitStepAction(id, "same-key", submission));
          em.getTransaction().rollback();
          return error.getResponse().getStatus();
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      });
      assertTrue(started.await(10, TimeUnit.SECONDS));
      assertThrows(TimeoutException.class, () -> result.get(1, TimeUnit.SECONDS));
      holder.getTransaction().commit();
      assertEquals(409, result.get(30, TimeUnit.SECONDS).intValue());
    } finally {
      if (holder.getTransaction().isActive()) holder.getTransaction().rollback();
      holder.close();
      pool.shutdownNow();
      assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
    }
  }

  private static int resolve(EntityManagerFactory factory, CountDownLatch gate, String id) throws Exception {
    EntityManager em = factory.createEntityManager();
    try {
      var service = service(em, false);
      gate.await();
      em.getTransaction().begin();
      try {
        StepAction result = service.resolveEscalation(id, new EscalationResolution(987651L, "SCRAP_DEVICE", "unsafe"));
        assertEquals(JobStatus.SCRAPPED, result.status());
        em.getTransaction().commit();
        return 200;
      } catch (jakarta.ws.rs.ClientErrorException ex) {
        em.getTransaction().rollback();
        return ex.getResponse().getStatus();
      }
    } finally {
      if (em.getTransaction().isActive()) em.getTransaction().rollback();
      em.close();
    }
  }

  private static JobService service(EntityManager em, boolean failAudit) throws Exception {
    var jobs = inject(new JobDao(), "em", em);
    var devices = inject(new DeviceDao(), "em", em);
    var history = inject(new JobHistoryDao(), "em", em);
    var auditDao = inject(new JobAuditDao(), "em", em);
    var organization = new Organization();
    organization.setId(987651L);
    organization.setStatus(OrgStatusType.ACTIVE);
    var user = new User();
    user.setId(987651L);
    user.setIssuer("i");
    user.setSubject("s");
    user.setOrganization(organization);
    user.setStatus(UserStatusType.ACTIVE);
    user.setRoles(Set.of("operator", "supervisor"));
    var identity = mock(SecurityIdentity.class);
    when(identity.getRealUser()).thenReturn(user);
    var organizations = mock(OrganizationDao.class);
    when(organizations.find(987651L)).thenReturn(Optional.of(organization));
    var authorization = new JobAuthorization();
    inject(authorization, "identity", identity);
    inject(authorization, "organizations", organizations);
    inject(authorization, "jobs", jobs);
    var deviceService = mock(DeviceService.class);
    when(deviceService.findDeviceType(987651L)).thenReturn(Optional.of(new DeviceType()));
    JobAuditService audit = failAudit ? mock(JobAuditService.class) : inject(new JobAuditService(), "auditDao", auditDao);
    if (failAudit) doThrow(new IllegalStateException("injected audit failure")).when(audit).appendHuman(any(), any(), anyString(), anyString());
    var service = new JobService();
    var configurations = mock(ConfigurationService.class);
    when(configurations.getEffectiveConfigurationPayload(any(), any())).thenAnswer(invocation ->
        em.createQuery("select p from ConfigurationPayload p", ConfigurationPayload.class).getSingleResult());
    when(configurations.getConfigurationPayloadById(anyLong())).thenAnswer(invocation ->
        em.find(ConfigurationPayload.class, invocation.getArgument(0)));
    inject(service, "configurationService", configurations);
    inject(service, "jobs", jobs);
    inject(service, "devices", devices);
    inject(service, "history", history);
    inject(service, "authorization", authorization);
    inject(service, "deviceService", deviceService);
    inject(service, "audit", audit);
    inject(service, "logger", mock(Logger.class));
    inject(service, "evidenceService", mock(JobEvidenceService.class));
    return service;
  }

  private static PGSimpleDataSource source(String url) {
    var source = new PGSimpleDataSource();
    source.setURL(url);
    source.setUser(System.getenv("TEST_POSTGRES_USER"));
    source.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    return source;
  }

  private static long count(PGSimpleDataSource source, String table) throws Exception {
    try (Connection c = source.getConnection(); var s = c.createStatement(); var rows = s.executeQuery("select count(*) from " + table)) {
      rows.next();
      return rows.getLong(1);
    }
  }

  private static <T> T inject(T target, String name, Object value) throws Exception {
    var field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
    return target;
  }
}