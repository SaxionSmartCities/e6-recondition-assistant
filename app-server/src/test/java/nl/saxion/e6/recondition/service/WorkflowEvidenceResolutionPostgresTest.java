package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.Persistence;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.repository.*;
import nl.saxion.e6.recondition.security.KeycloakJwtUserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class WorkflowEvidenceResolutionPostgresTest {
  @Test
  void pendingFinalWaiverRollbackRetryAndCompetingWrites() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var db = new PostgresTestDatabase(url)) {
      var source = db.source();
      Flyway.configure().dataSource(source).load().migrate();
      db.clearSeedData();
      try (var c = source.getConnection(); var s = c.createStatement()) {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (101, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (101, 101, 'a@org.test', 'i', 'a', 'ACTIVE')");
        s.execute("INSERT INTO user_role(user_id, role_name) VALUES (101, 'operator'), (101, 'technician')");
        s.execute("INSERT INTO device_family(id) VALUES (101)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (101, 101)");
        s.execute("INSERT INTO configuration_set(id, device_family_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (101, 101, 'ORGANIZATION', 101, 'org', now(), 101)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (101, 101, 1, 'PUBLISHED', 0, false, true, now(), 101)");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 101)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (101, 'Check', 'check', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 101, true)");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (101, 101, 'check', 'REPLACE', 1, 0, now(), 101)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (101, 101, 1)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
           var executor = Executors.newSingleThreadExecutor()) {
        var em = factory.createEntityManager();
        try {
          em.getTransaction().begin();
          var app = service(em, false);
          var started = app.start(101, "serial", "start");
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          var pending = app.answer(started.jobId(), started.state().revision(), started.state().cursor(), WorkflowOutcome.Answer.PASS);
          assertEquals(WorkflowLifecycle.PENDING_EVIDENCE, pending.state().lifecycle());
          long requirement = app.requirements.findOutstandingByJob(started.jobId()).getFirst().getId();
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          var failing = service(em, true);
          assertThrows(IllegalStateException.class, () -> failing.resolveEvidence(started.jobId(), pending.state().revision(), requirement, "rollback", null, "unavailable"));
          em.getTransaction().rollback();
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          assertEquals(1, app.requirements.findOutstandingByJob(started.jobId()).size());
          var resolved = app.resolveEvidence(started.jobId(), pending.state().revision(), requirement, "waiver", null, "unavailable");
          assertEquals(WorkflowLifecycle.COMPLETED, resolved.state().lifecycle());
          var waitingPid = new CompletableFuture<Integer>();
          var competing = executor.submit(() -> {
            var other = factory.createEntityManager();
            try {
              other.getTransaction().begin();
              var otherApp = service(other, false);
              waitingPid.complete(((Number) other.createNativeQuery("select pg_backend_pid()").getSingleResult()).intValue());
              assertThrows(OptimisticLockException.class, () -> otherApp.resolveEvidence(started.jobId(), pending.state().revision(), requirement, "other", null, "other reason"));
              other.getTransaction().rollback();
            } finally {
              if (other.getTransaction().isActive()) other.getTransaction().rollback();
              other.close();
            }
            return null;
          });
          int pid = waitingPid.get(10, TimeUnit.SECONDS);
          try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            boolean blocked = false;
            while (!blocked && System.nanoTime() < deadline) {
              try (var c = source.getConnection(); var s = c.prepareStatement("select cardinality(pg_blocking_pids(?)) > 0")) {
                s.setInt(1, pid);
                try (var rs = s.executeQuery()) { rs.next(); blocked = rs.getBoolean(1); }
              }
              if (!blocked) Thread.sleep(25);
            }
            assertTrue(blocked, "competing resolution must wait for job lock");
          } finally { em.getTransaction().commit(); }
          competing.get(10, TimeUnit.SECONDS);
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          assertEquals(resolved, app.resolveEvidence(started.jobId(), pending.state().revision(), requirement, "waiver", null, "unavailable"));
          var retryApp = app;
          assertThrows(JobWorkflowApplicationService.StartConflict.class, () -> retryApp.resolveEvidence(started.jobId(), pending.state().revision(), requirement, "waiver", null, "changed"));
          assertTrue(app.requirements.findOutstandingByJob(started.jobId()).isEmpty());
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          var second = app.start(101, "second", "second-start");
          var secondPending = app.answer(second.jobId(), second.state().revision(), second.state().cursor(), WorkflowOutcome.Answer.PASS);
          long secondRequirement = app.requirements.findOutstandingByJob(second.jobId()).getFirst().getId();
          em.getTransaction().commit();
          UUID evidence = UUID.randomUUID();
          try (var c = source.getConnection(); var s = c.createStatement()) {
            s.execute("INSERT INTO file_descriptor(id, owned_by, index_key, filename, file_size, system_file, temp_file, created_at, created_by) VALUES (101, 101, 'abcd', 'final.png', 10, false, false, now(), 101)");
            s.execute("INSERT INTO staged_workflow_evidence(evidence_id, organization_id, actor_id, job_id, context, content_type, sha256, file_id, expected_revision) VALUES ('" + evidence + "', 101, 101, '" + second.jobId() + "', 'FINAL', 'image/png', 'digest', 101, 0)");
          }
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          var attached = app.resolveEvidence(second.jobId(), secondPending.state().revision(), secondRequirement, "attach", evidence, null);
          assertEquals(WorkflowLifecycle.COMPLETED, attached.state().lifecycle());
          assertTrue(app.requirements.findOutstandingByJob(second.jobId()).isEmpty());
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          assertEquals(attached, app.resolveEvidence(second.jobId(), secondPending.state().revision(), secondRequirement, "attach", evidence, null));
          em.getTransaction().commit();
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
    }
  }

  private static JobWorkflowApplicationService service(EntityManager em, boolean failAudit) throws Exception {
    var actor = em.find(User.class, 101L);
    var tokenUser = new User();
    tokenUser.setIssuer(actor.getIssuer()); tokenUser.setSubject(actor.getSubject());
    var org = new Organization(); org.setManagedId(actor.getOrganization().getManagedId());
    tokenUser.setOrganization(org); tokenUser.setRoles(actor.getRoles());
    var token = mock(JsonWebToken.class);
    var identity = mock(SecurityIdentity.class);
    when(identity.getToken()).thenReturn(token); when(identity.getRealUser()).thenReturn(actor);
    var mapper = mock(KeycloakJwtUserMapper.class); when(mapper.mapToUser(token)).thenReturn(tokenUser);
    var jobs = inject(new JobDao(), "em", em);
    var payloads = inject(inject(new ConfigurationPayloadDao(), "em", em), "identity", identity);
    var resolver = new WorkflowSnapshotResolver();
    resolver.versions = inject(new ConfigurationVersionDao(), "em", em); resolver.payloads = payloads; resolver.objectMapper = new ObjectMapper();
    var runtime = new JobWorkflowPersistence();
    inject(runtime, "jobs", jobs); inject(runtime, "revisions", inject(new JobRevisionBoundary(), "jobs", jobs));
    inject(runtime, "states", inject(inject(new JobWorkflowStateDao(), "em", em), "jobs", jobs));
    inject(runtime, "events", inject(new JobWorkflowEventDao(), "em", em));
    inject(runtime, "eventOutcomes", inject(new JobWorkflowRuleAnswerDao(), "em", em));
    inject(runtime, "invalidations", inject(new JobWorkflowInvalidationDao(), "em", em));
    var devices = mock(DeviceService.class); when(devices.findDeviceType(101L)).thenReturn(Optional.of(em.find(DeviceType.class, 101L)));
    var audit = failAudit ? mock(JobAuditService.class) : inject(new JobAuditService(), "auditDao", inject(new JobAuditDao(), "em", em));
    if (failAudit) doThrow(new IllegalStateException("injected failure")).when(audit).appendHuman(any(), any(), anyString(), anyString());
    var app = new JobWorkflowApplicationService();
    app.authorization = new JobAuthorization(); app.authorization.identity = identity; app.authorization.tokenMapper = mapper;
    app.authorization.users = inject(new UserDao(), "em", em);
    app.jobs = jobs; app.startIdempotency = inject(new JobStartRequestDao(), "em", em);
    app.revisions = inject(new JobRevisionBoundary(), "jobs", jobs); app.devices = inject(new DeviceDao(), "em", em);
    app.deviceService = devices; app.resolver = resolver; app.runtime = runtime; app.payloads = payloads;
    app.audit = audit; app.json = new ObjectMapper();
    app.requirements = inject(new WorkflowEvidenceRequirementDao(), "em", em);
    app.resolutionRequests = inject(new WorkflowEvidenceResolutionRequestDao(), "em", em);
    app.waivers = inject(new WorkflowEvidenceWaiverDao(), "em", em);
    app.evidence = new WorkflowEvidenceAssociationService(); app.evidence.associations = inject(new WorkflowEvidenceAssociationDao(), "em", em);
    return app;
  }

  private static <T> T inject(T target, String name, Object value) throws Exception {
    var field = target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target, value); return target;
  }
}
