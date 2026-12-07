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
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (102, 'Check two', 'check-two', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 101, true)");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (101, 101, 'check', 'REPLACE', 1, 0, now(), 101)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (101, 101, 1)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (101, 102, 2)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
           var executor = Executors.newSingleThreadExecutor()) {
        var em = factory.createEntityManager();
        try {
          em.getTransaction().begin();
          var app = service(em, false);
          var started = app.start(101, "serial", "start");
          em.getTransaction().commit();
          UUID original = UUID.randomUUID();
          UUID replacement = UUID.randomUUID();
          UUID replacement2 = UUID.randomUUID();
          try (var c = source.getConnection(); var s = c.createStatement()) {
            s.execute("INSERT INTO file_descriptor(id, owned_by, index_key, filename, file_size, system_file, temp_file, created_at, created_by) VALUES (201, 101, 'efgh', 'intake.png', 10, false, false, now(), 101)");
            for (var photo : List.of(original, replacement, replacement2))
              s.execute("INSERT INTO staged_workflow_evidence(evidence_id, organization_id, actor_id, job_id, context, content_type, sha256, file_id, expected_revision) VALUES ('" + photo + "', 101, 101, '" + started.jobId() + "', 'INTAKE', 'image/png', 'digest', 201, 0)");
          }
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          app.evidence.associate(List.of(original), em.find(User.class, 101L), started.jobId(), null,
              started.history().getFirst().id(), nl.saxion.e6.recondition.domain.EvidenceContext.INTAKE, null, null);
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          var failingCorrection = service(em, true);
          assertThrows(IllegalStateException.class, () -> failingCorrection.correctEvidence(started.jobId(), started.state().revision(), original, original, replacement, "wrong photo", "rollback-correction"));
          em.getTransaction().rollback();
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          assertTrue(app.corrections.findByOriginal(original).isEmpty());
          assertEquals(1, count(em, "workflow_evidence_association"));
          assertEquals(0, count(em, "workflow_evidence_correction_request"));
          assertEquals(0, ((Number) em.createNativeQuery("select count(*) from job_audit_event where event_type = 'EVIDENCE_CORRECTED'").getSingleResult()).longValue());
          assertEquals(started.state().revision(), app.runtime.readState(started.jobId(), 101).orElseThrow().revision());
          var corrected = app.correctEvidence(started.jobId(), started.state().revision(), original, original, replacement, "wrong photo", "correction");
          assertEquals(1, app.corrections.findByJob(started.jobId()).size());
          assertTrue(app.corrections.findByJob(UUID.randomUUID()).isEmpty());
          int blockerPid = ((Number) em.createNativeQuery("select pg_backend_pid()").getSingleResult()).intValue();
          var correctionPid = new CompletableFuture<Integer>();
          var competingCorrection = executor.submit(() -> {
            var other = factory.createEntityManager();
            try {
              other.getTransaction().begin();
              var otherApp = service(other, false);
              correctionPid.complete(((Number) other.createNativeQuery("select pg_backend_pid()").getSingleResult()).intValue());
              assertThrows(OptimisticLockException.class, () -> otherApp.correctEvidence(started.jobId(), started.state().revision(), original, original, replacement2, "competing", "competing"));
              other.getTransaction().rollback();
            } finally {
              if (other.getTransaction().isActive()) other.getTransaction().rollback();
              other.close();
            }
            return null;
          });
          try {
            int waiting = correctionPid.get(10, TimeUnit.SECONDS);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            boolean blocked = false;
            while (!blocked && System.nanoTime() < deadline) {
              try (var c = source.getConnection(); var s = c.prepareStatement("select ? = any(pg_blocking_pids(?))")) {
                s.setInt(1, blockerPid); s.setInt(2, waiting);
                try (var rs = s.executeQuery()) { rs.next(); blocked = rs.getBoolean(1); }
              }
              if (!blocked) Thread.sleep(25);
            }
            assertTrue(blocked, "competing correction must wait for the job lock");
          } finally { em.getTransaction().commit(); }
          competingCorrection.get(10, TimeUnit.SECONDS);
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          assertEquals(2, count(em, "workflow_evidence_association"));
          assertEquals(1, count(em, "workflow_evidence_correction"));
          assertEquals(1, count(em, "workflow_evidence_correction_request"));
          assertEquals(1, ((Number) em.createNativeQuery("select count(*) from job_audit_event where event_type = 'EVIDENCE_CORRECTED'").getSingleResult()).longValue());
          assertEquals(started.state().revision() + 1, app.runtime.readState(started.jobId(), 101).orElseThrow().revision());
          assertEquals(replacement, app.corrections.findCurrentDesignation(original).getEvidence().getId());
          assertEquals(corrected, app.correctEvidence(started.jobId(), started.state().revision(), original, original, replacement, "wrong photo", "correction"));
          var correctionApp = app;
          assertThrows(JobWorkflowApplicationService.StartConflict.class, () -> correctionApp.correctEvidence(started.jobId(), started.state().revision(), original, original, replacement, "changed", "correction"));
          assertThrows(OptimisticLockException.class, () -> correctionApp.correctEvidence(started.jobId(), started.state().revision(), original, replacement, replacement2, "second", "stale"));
          assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> correctionApp.correctEvidence(started.jobId(), corrected.state().revision(), replacement, replacement, replacement2, "second", "root"));
          assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> correctionApp.correctEvidence(started.jobId(), corrected.state().revision(), original, original, replacement2, "second", "current"));
          var correctedAgain = app.correctEvidence(started.jobId(), corrected.state().revision(), original, replacement, replacement2, "second", "correction2");
          assertEquals(2, app.corrections.findByOriginal(original).size());
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          var firstAnswer = app.answer(started.jobId(), correctedAgain.state().revision(), started.state().cursor(), WorkflowOutcome.Answer.PASS);
          var orchestrator = new JobWorkflowAnswerOrchestrator();
          orchestrator.service = app;
          var held = orchestrator.command(started.jobId(), firstAnswer.state().revision(), firstAnswer.state().cursor(), nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.HOLD);
          var resumed = orchestrator.command(started.jobId(), held.state().revision(), held.state().cursor(), nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.RESUME);
          assertEquals(started.state().cursor(), resumed.state().cursor());
          assertEquals(2, app.corrections.findByOriginal(original).size());
          assertEquals(replacement2, app.corrections.findCurrentDesignation(original).getEvidence().getId());
          assertEquals(3, count(em, "workflow_evidence_association"));
          var repeated = app.answer(started.jobId(), resumed.state().revision(), resumed.state().cursor(), WorkflowOutcome.Answer.PASS);
          var pending = app.answer(started.jobId(), repeated.state().revision(), repeated.state().cursor(), WorkflowOutcome.Answer.PASS);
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
          assertEquals(2, app.corrections.findByOriginal(original).size());
          assertEquals(3, count(em, "workflow_evidence_association"));
          assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> retryApp.correctEvidence(started.jobId(), resolved.state().revision(), original, replacement2, UUID.randomUUID(), "closed", "closed"));
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          var second = app.start(101, "second", "second-start");
          var secondFirst = app.answer(second.jobId(), second.state().revision(), second.state().cursor(), WorkflowOutcome.Answer.PASS);
          var secondPending = app.answer(second.jobId(), secondFirst.state().revision(), secondFirst.state().cursor(), WorkflowOutcome.Answer.PASS);
          long secondRequirement = app.requirements.findOutstandingByJob(second.jobId()).getFirst().getId();
          em.getTransaction().commit();
          UUID evidence = UUID.randomUUID();
          UUID reopenedReplacement = UUID.randomUUID();
          try (var c = source.getConnection(); var s = c.createStatement()) {
            s.execute("INSERT INTO file_descriptor(id, owned_by, index_key, filename, file_size, system_file, temp_file, created_at, created_by) VALUES (101, 101, 'abcd', 'final.png', 10, false, false, now(), 101)");
            s.execute("INSERT INTO staged_workflow_evidence(evidence_id, organization_id, actor_id, job_id, context, content_type, sha256, file_id, expected_revision) VALUES ('" + evidence + "', 101, 101, '" + second.jobId() + "', 'FINAL', 'image/png', 'digest', 101, 0)");
            s.execute("INSERT INTO staged_workflow_evidence(evidence_id, organization_id, actor_id, job_id, context, content_type, sha256, file_id, expected_revision) VALUES ('" + reopenedReplacement + "', 101, 101, '" + second.jobId() + "', 'FINAL', 'image/png', 'digest', 101, 0)");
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
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          var undoOrchestrator = new JobWorkflowAnswerOrchestrator();
          undoOrchestrator.service = app;
          var reopened = undoOrchestrator.command(second.jobId(), attached.state().revision(), attached.state().cursor(), nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.UNDO);
          assertEquals(WorkflowLifecycle.ON_HOLD, reopened.state().lifecycle());
          assertEquals(evidence, app.corrections.findCurrentDesignation(evidence).getEvidence().getId());
          assertTrue(app.requirements.findOutstandingByJob(second.jobId()).isEmpty());
          var correctedAfterUndo = app.correctEvidence(second.jobId(), reopened.state().revision(), evidence, evidence, reopenedReplacement, "updated photo", "reopened-correction");
          assertEquals(reopenedReplacement, app.corrections.findCurrentDesignation(evidence).getEvidence().getId());
          assertEquals(1, app.corrections.findByOriginal(evidence).size());
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          assertEquals(reopenedReplacement, app.corrections.findCurrentDesignation(evidence).getEvidence().getId());
          undoOrchestrator.service = app;
          var resumedAfterUndo = undoOrchestrator.command(second.jobId(), correctedAfterUndo.state().revision(), correctedAfterUndo.state().cursor(), nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.RESUME);
          var firstAgain = app.answer(second.jobId(), resumedAfterUndo.state().revision(), resumedAfterUndo.state().cursor(), WorkflowOutcome.Answer.PASS);
          var finalAgain = app.answer(second.jobId(), firstAgain.state().revision(), firstAgain.state().cursor(), WorkflowOutcome.Answer.PASS);
          assertEquals(WorkflowLifecycle.PENDING_EVIDENCE, finalAgain.state().lifecycle());
          var newRequirements = app.requirements.findOutstandingByJob(second.jobId());
          assertEquals(1, newRequirements.size());
          assertNotEquals(secondRequirement, newRequirements.getFirst().getId());
          assertEquals(nl.saxion.e6.recondition.domain.EvidenceContext.FINAL, newRequirements.getFirst().getContext());
          assertEquals(2, app.requirements.findByJob(second.jobId()).size());
          assertEquals(1, app.corrections.findByOriginal(evidence).size());
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          em.createNativeQuery("update configuration_version set intake_photo_required = true where id = 101").executeUpdate();
          app = service(em, false);
          var third = app.start(101, "third", "third-start");
          long intakeRequirement = app.requirements.findOutstandingByJob(third.jobId()).getFirst().getId();
          var waived = app.resolveEvidence(third.jobId(), third.state().revision(), intakeRequirement, "intake-waiver", null, "camera unavailable");
          var thirdAnswer = app.answer(third.jobId(), waived.state().revision(), waived.state().cursor(), WorkflowOutcome.Answer.PASS);
          var thirdOrchestrator = new JobWorkflowAnswerOrchestrator();
          thirdOrchestrator.service = app;
          var thirdHeld = thirdOrchestrator.command(third.jobId(), thirdAnswer.state().revision(), thirdAnswer.state().cursor(), nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.HOLD);
          var thirdResumed = thirdOrchestrator.command(third.jobId(), thirdHeld.state().revision(), thirdHeld.state().cursor(), nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.RESUME);
          assertEquals(third.state().cursor(), thirdResumed.state().cursor());
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          app = service(em, false);
          assertTrue(app.requirements.findOutstandingByJob(third.jobId()).isEmpty());
          var waivers = em.createQuery("select w from WorkflowEvidenceWaiver w where w.requirement.id = :id", nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceWaiver.class)
              .setParameter("id", intakeRequirement).getResultList();
          assertEquals(1, waivers.size());
          assertEquals("camera unavailable", waivers.getFirst().getReason());
          assertEquals(101L, waivers.getFirst().getActor().getId());
          em.getTransaction().commit();
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
    }
  }

  private static long count(EntityManager em, String table) {
    return ((Number) em.createNativeQuery("select count(*) from " + table).getSingleResult()).longValue();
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
    app.corrections = inject(new WorkflowEvidenceCorrectionDao(), "em", em);
    app.waivers = inject(new WorkflowEvidenceWaiverDao(), "em", em);
    app.evidence = new WorkflowEvidenceAssociationService(); app.evidence.associations = inject(new WorkflowEvidenceAssociationDao(), "em", em);
    return app;
  }

  private static <T> T inject(T target, String name, Object value) throws Exception {
    var field = target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target, value); return target;
  }
}
