package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import nl.saxion.e6.recondition.domain.entity.Job;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.Persistence;
import jakarta.ws.rs.ForbiddenException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.repository.*;
import nl.saxion.e6.recondition.security.KeycloakJwtUserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

/** Real PostgreSQL DAOs with caller-managed transactions; CDI interceptors are not active. */
class JobWorkflowApplicationServicePostgresTest {
  @Test
  void evidenceActionTransactionsAndConcurrentSubmissions() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var db = new PostgresTestDatabase(url)) {
      var source = db.source();
      Flyway.configure().dataSource(source).load().migrate();
      db.clearSeedData();
      try (var c = source.getConnection(); var s = c.createStatement()) {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (101, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (101, 101, 'a@org.test', 'i', 'a', 'ACTIVE'), (102, 101, 'b@org.test', 'i', 'b', 'ACTIVE')");
        s.execute("INSERT INTO user_role(user_id, role_name) VALUES (101, 'operator'), (102, 'technician')");
        s.execute("INSERT INTO device_family(id) VALUES (101)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (101, 101)");
        s.execute("INSERT INTO configuration_set(id, device_family_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (101, 101, 'ORGANIZATION', 101, 'org', now(), 101)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (101, 101, 1, 'PUBLISHED', 0, false, false, now(), 101)");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 101)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (101, 'Check', 'check', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 101, true)");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (101, 101, 'check', 'REPLACE', 1, 0, now(), 101)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (101, 101, 1)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
           var executor = Executors.newSingleThreadExecutor()) {
        var em = factory.createEntityManager();
        try {
          var intake = stage(source, 1, 101, null, "start-token", "INTAKE");
          var extra = stage(source, 2, 101, null, "start-token", "INTAKE");
          em.getTransaction().begin();
          assertThrows(IllegalStateException.class,
              () -> service(em, 101, true).start(101, "serial", "start-token", Set.of(intake)));
          em.getTransaction().rollback();
          assertEquals(2, count(source, "staged_workflow_evidence"));
          assertEquals(0, count(source, "workflow_evidence_association"));
          assertEquals(0, count(source, "job_start_request"));
          assertEquals(0, count(source, "job"));
          assertEquals(0, count(source, "job_workflow_event"));
          em.clear();
          em.getTransaction().begin();
          var started = service(em, 101, false).start(101, "serial", "start-token", Set.of(intake));
          int blocker = pid(em);
          var startPid = new CompletableFuture<Integer>();
          var retry = executor.submit(() -> {
            var other = factory.createEntityManager();
            try {
              other.getTransaction().begin();
              var application = service(other, 101, false);
              startPid.complete(pid(other));
              var result = application.start(101, "serial", "start-token", Set.of(intake));
              other.getTransaction().commit();
              return result;
            } finally {
              if (other.getTransaction().isActive()) other.getTransaction().rollback();
              other.close();
            }
          });
          try { assertBlockedBy(source, startPid.get(10, TimeUnit.SECONDS), blocker); }
          finally { em.getTransaction().commit(); }
          assertEquals(started, retry.get(20, TimeUnit.SECONDS));
          assertTrue(started.jobId() > 0);
          assertEquals(1, count(source, "job"));
          assertEquals(1, count(source, "job_start_request"));
          em.clear();
          em.getTransaction().begin();
          assertThrows(JobWorkflowApplicationService.StartConflict.class,
              () -> service(em, 101, false).start(101, "serial", "start-token", Set.of(extra)));
          assertThrows(JobWorkflowApplicationService.StartConflict.class,
              () -> service(em, 101, false).start(101, "serial", "start-token", Set.of()));
          em.getTransaction().rollback();

          var defect = stage(source, 3, 101, started.jobId(), null, "DEFECT");
          var finalPhoto = stage(source, 4, 101, started.jobId(), null, "FINAL");
          em.clear();
          em.getTransaction().begin();
          var previewService = service(em, 101, false);
          var preview = previewService.previewAnswer(started.jobId(), started.state().revision(), started.state().cursor(), WorkflowOutcome.Answer.PASS);
          assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Status.COMPLETED, preview.disposition());
          assertNull(previewService.previewAnswer(started.jobId(), started.state().revision(), started.state().cursor(), WorkflowOutcome.Answer.FAIL).disposition());
          em.getTransaction().commit();
          assertEquals(4, count(source, "staged_workflow_evidence"));
          assertEquals(1, count(source, "workflow_evidence_association"));
          assertEquals(1, count(source, "job_workflow_event"));
          assertEquals(0, count(source, "job_workflow_rule_answer"));
          assertEquals(1, count(source, "job_audit_event"));
          em.clear();
          em.getTransaction().begin();
          var failing = new JobWorkflowAnswerOrchestrator();
          failing.service = service(em, 101, true); failing.recorder = mock(JobWorkflowFailureRecorder.class);
          assertThrows(IllegalStateException.class, () -> failing.answer(started.jobId(), started.state().revision(),
              started.state().cursor(), WorkflowOutcome.Answer.PASS, Set.of(defect), Set.of(finalPhoto)));
          em.getTransaction().rollback();
          assertEquals(4, count(source, "staged_workflow_evidence"));
          assertEquals(1, count(source, "workflow_evidence_association"));
          assertEquals(1, count(source, "job_workflow_event"));
          assertEquals(0, count(source, "job_workflow_rule_answer"));
          assertEquals(1, count(source, "job_audit_event"));
          em.clear();
          em.getTransaction().begin();
          assertEquals(started, service(em, 101, false).read(started.jobId()));
          var winner = new JobWorkflowAnswerOrchestrator();
          winner.service = service(em, 101, false); winner.recorder = mock(JobWorkflowFailureRecorder.class);
          var completed = winner.answer(started.jobId(), started.state().revision(), started.state().cursor(),
              WorkflowOutcome.Answer.PASS, Set.of(defect), Set.of(finalPhoto));
          blocker = pid(em);
          var actionPid = new CompletableFuture<Integer>();
          var rival = executor.submit(() -> {
            var other = factory.createEntityManager();
            try {
              other.getTransaction().begin();
              var competing = new JobWorkflowAnswerOrchestrator();
              competing.service = service(other, 101, false); competing.recorder = mock(JobWorkflowFailureRecorder.class);
              actionPid.complete(pid(other));
              assertThrows(OptimisticLockException.class, () -> competing.answer(started.jobId(), started.state().revision(),
                  started.state().cursor(), WorkflowOutcome.Answer.PASS, Set.of(defect), Set.of(finalPhoto)));
            } finally {
              if (other.getTransaction().isActive()) other.getTransaction().rollback();
              other.close();
            }
            return null;
          });
          try { assertBlockedBy(source, actionPid.get(10, TimeUnit.SECONDS), blocker); }
          finally { em.getTransaction().commit(); }
          rival.get(20, TimeUnit.SECONDS);
          assertEquals("COMPLETED", completed.state().lifecycle().name());
          assertEvidence(source, started.jobId(), "ANSWER", "DEFECT", null, 1);
          assertEvidence(source, started.jobId(), "ANSWER", "FINAL", "COMPLETED", 1);

          for (var decision : List.of(nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.SCRAP_DEVICE,
              nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.TERMINATE)) {
            em.clear();
            em.getTransaction().begin();
            var reviewStart = service(em, 101, false).start(101, "review-" + decision, "review-" + decision);
            var operator = new JobWorkflowAnswerOrchestrator();
            operator.service = service(em, 101, false); operator.recorder = mock(JobWorkflowFailureRecorder.class);
            var escalated = operator.command(reviewStart.jobId(), reviewStart.state().revision(), reviewStart.state().cursor(),
                nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.TECH_REVIEW);
            em.getTransaction().commit();
            var reviewPhoto = stage(source, decision == nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.SCRAP_DEVICE ? 5 : 6,
                102, reviewStart.jobId(), null, "FINAL");
            em.clear();
            em.getTransaction().begin();
            var reviewer = new JobWorkflowAnswerOrchestrator();
            reviewer.service = service(em, 102, false); reviewer.recorder = mock(JobWorkflowFailureRecorder.class);
            var reviewed = reviewer.review(reviewStart.jobId(), escalated.state().revision(), decision, "reviewed", Set.of(reviewPhoto));
            em.getTransaction().commit();
            String disposition = decision == nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.SCRAP_DEVICE ? "SCRAPPED" : "TERMINATED";
            assertEquals(disposition, reviewed.state().lifecycle().name());
            assertEvidence(source, reviewStart.jobId(), "REVIEW", "FINAL", disposition, 1);
          }
          var repairIntake = stage(source, 7, 101, null, "repair-terminate", "INTAKE");
          em.clear();
          em.getTransaction().begin();
          var repairStart = service(em, 101, false).start(101, "repair-terminate", "repair-terminate", Set.of(repairIntake));
          var operator = new JobWorkflowAnswerOrchestrator();
          operator.service = service(em, 101, false); operator.recorder = mock(JobWorkflowFailureRecorder.class);
          var escalated = operator.command(repairStart.jobId(), repairStart.state().revision(), repairStart.state().cursor(),
              nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.TECH_REVIEW);
          var technician = new JobWorkflowAnswerOrchestrator();
          technician.service = service(em, 102, false); technician.recorder = mock(JobWorkflowFailureRecorder.class);
          var repair = technician.review(repairStart.jobId(), escalated.state().revision(),
              nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.REPAIR, "repair");
          var repaired = technician.repairDecision(repairStart.jobId(), repair.state().revision(),
              nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.RepairDecision.REPAIR_DONE, "fixed", Set.of());
          em.getTransaction().commit();
          int eventsBefore = count(source, "job_workflow_event");
          int auditsBefore = count(source, "job_audit_event");
          em.clear();
          em.getTransaction().begin();
          var failingTermination = new JobWorkflowAnswerOrchestrator();
          failingTermination.service = service(em, 101, true); failingTermination.recorder = mock(JobWorkflowFailureRecorder.class);
          assertThrows(IllegalStateException.class, () -> failingTermination.terminate(repairStart.jobId(),
              repaired.state().revision(), repaired.state().cursor(), "cannot continue"));
          em.getTransaction().rollback();
          assertEquals(eventsBefore, count(source, "job_workflow_event"));
          assertEquals(auditsBefore, count(source, "job_audit_event"));
          em.clear();
          em.getTransaction().begin();
          operator.service = service(em, 101, false);
          var terminated = operator.terminate(repairStart.jobId(), repaired.state().revision(), repaired.state().cursor(), "cannot continue");
          em.getTransaction().commit();
          assertEvidence(source, repairStart.jobId(), "START", "INTAKE", null, 1);
          em.clear();
          em.getTransaction().begin();
          var loaded = service(em, 101, false).read(repairStart.jobId());
          assertEquals(terminated, loaded);
          assertEquals("TERMINATED", loaded.state().lifecycle().name());
          assertEquals(List.of("START", "TECH_REVIEW", "REVIEW", "REPAIR_DECISION", "TERMINATE"),
              loaded.history().stream().map(JobWorkflowPersistence.Event::type).toList());
          assertEquals(101L, em.find(nl.saxion.e6.recondition.domain.entity.Job.class, repairStart.jobId()).getOperatorId());
           var audit = inject(new JobAuditDao(), "em", em).list(repairStart.jobId(), 101).stream()
              .filter(a -> a.getDetail().contains("cannot continue")).findFirst().orElseThrow();
          assertEquals("i", audit.getActorIssuer());
          assertEquals("a", audit.getActorSubject());
          em.getTransaction().commit();
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
    }
  }

  private static UUID stage(javax.sql.DataSource source, int number, long actor, Long job, String token, String context) throws Exception {
    UUID id = UUID.randomUUID();
    try (var c = source.getConnection(); var s = c.createStatement()) {
      s.execute("INSERT INTO file_descriptor(id, owned_by, index_key, filename, file_size, system_file, temp_file, created_at, created_by) VALUES (" + number + ", 101, 'abcd', 'file" + number + ".png', 10, false, false, now(), " + actor + ")");
      s.execute("INSERT INTO staged_workflow_evidence(evidence_id, organization_id, actor_id, job_id, start_token, context, content_type, sha256, file_id, expected_revision) VALUES ('" + id + "', 101, " + actor + ", " + (job == null ? "NULL" : "'" + job + "'") + ", " + (token == null ? "NULL" : "'" + token + "'") + ", '" + context + "', 'image/png', 'digest', " + number + ", " + (job == null ? "NULL" : "0") + ")");
    }
    return id;
  }

  private static void assertEvidence(javax.sql.DataSource source, Long job, String event, String context, String disposition, int expected) throws Exception {
    try (var c = source.getConnection(); var s = c.prepareStatement("SELECT count(*) FROM workflow_evidence_association a JOIN job_workflow_event e ON e.id = a.event_id WHERE a.job_id = ? AND e.event_type = ? AND a.context = ? AND a.disposition IS NOT DISTINCT FROM ?")) {
      s.setObject(1, job); s.setString(2, event); s.setString(3, context); s.setString(4, disposition);
      try (var rows = s.executeQuery()) { rows.next(); assertEquals(expected, rows.getInt(1)); }
    }
  }
  @Test
  void publishedVersionIsUsedByWaitingStartAndExistingSnapshotRemainsPinned() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var db = new PostgresTestDatabase(url)) {
      var source = db.source();
      Flyway.configure().dataSource(source).load().migrate();
      db.clearSeedData();
      try (var c = source.getConnection(); var s = c.createStatement()) {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (101, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (101, 101, 'a@org.test', 'i', 'a', 'ACTIVE')");
        s.execute("INSERT INTO user_role(user_id, role_name) VALUES (101, 'operator')");
        s.execute("INSERT INTO device_family(id) VALUES (101)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (101, 101)");
        s.execute("INSERT INTO configuration_set(id, device_family_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (101, 101, 'ORGANIZATION', 101, 'org', now(), 101)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (101, 101, 1, 'PUBLISHED', 0, false, false, now(), 101), (102, 101, 2, 'DRAFT', 0, false, false, now(), 101)");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 101)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (101, 'Check', 'check', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 101, true)");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (101, 101, 'check', 'REPLACE', 1, 0, now(), 101), (102, 102, 'check', 'REPLACE', 1, 0, now(), 101)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (101, 101, 1), (102, 101, 1)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
          var executor = Executors.newSingleThreadExecutor()) {
        var em = factory.createEntityManager();
        try {
          em.getTransaction().begin();
          var old = service(em, 101, false).start(101, "old-device", "old-token");
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          var versions = inject(new ConfigurationVersionDao(), "em", em);
          var auth = mock(ConfigurationAuthorization.class);
          var impact = new PublicationImpactService();
          impact.versions = versions;
          impact.types = inject(new DeviceTypeDao(), "em", em);
          impact.authorization = auth;
          impact.resolver = new WorkflowSnapshotResolver();
          impact.resolver.objectMapper = new ObjectMapper();
          var write = new ConfigurationWriteService();
          inject(write, "versions", versions);
          inject(write, "authorization", auth);
          inject(write, "publicationImpact", impact);
          var report = impact.calculate(102L);
          assertEquals(1, report.availability().size());
          assertTrue(report.availability().getFirst().available());
          write.publish(101L, 102L, report.candidateRevision(), report.fingerprint(), false);
          int blocker = pid(em);
          var waitingPid = new CompletableFuture<Integer>();
          var waiting = executor.submit(() -> {
            var other = factory.createEntityManager();
            try {
              other.getTransaction().begin();
              waitingPid.complete(pid(other));
              var started = service(other, 101, false).start(101, "new-device", "new-token");
              other.getTransaction().commit();
              return started.state().snapshot();
            } finally {
              if (other.getTransaction().isActive()) other.getTransaction().rollback();
              other.close();
            }
          });
          try { assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker); }
          finally { em.getTransaction().commit(); }
          var mapper = new ObjectMapper();
          assertEquals("102", mapper.readTree(waiting.get(10, TimeUnit.SECONDS)).path("sourceConfigurations").get(0).path("id").asText());
          em.clear();
          em.getTransaction().begin();
          var reloaded = service(em, 101, false).read(old.jobId());
          assertEquals(old.configurationPayloadId(), reloaded.configurationPayloadId());
          assertEquals("101", mapper.readTree(reloaded.state().snapshot()).path("sourceConfigurations").get(0).path("id").asText());
          assertEquals(old.configurationPayloadId(), service(em, 101, false).start(101, "old-device", "old-token").configurationPayloadId());
          em.getTransaction().commit();
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
    }
  }
  @Test
  void startsAndPersistsOrganizationOnlyWorkflow() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var db = new PostgresTestDatabase(url)) {
      var source = db.source();
      Flyway.configure().dataSource(source).load().migrate();
      db.clearSeedData();
      try (var c = source.getConnection(); var s = c.createStatement()) {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (101, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (101, 101, 'a@org.test', 'i', 'a', 'ACTIVE')");
        s.execute("INSERT INTO user_role(user_id, role_name) VALUES (101, 'operator')");
        s.execute("INSERT INTO device_family(id) VALUES (101)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (101, 101)");
        s.execute("INSERT INTO configuration_set(id, device_family_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (101, 101, 'ORGANIZATION', 101, 'org', now(), 101)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (101, 101, 1, 'PUBLISHED', 0, false, false, now(), 101)");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 101)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (101, 'Check', 'check', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 101, true)");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (101, 101, 'check', 'REPLACE', 1, 0, now(), 101)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (101, 101, 1)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        var em = factory.createEntityManager();
        try {
          em.getTransaction().begin();
          var unavailableService = service(em, 101, true);
          assertEquals("injected failure", assertThrows(IllegalStateException.class,
              () -> unavailableService.start(101, "serial", "serial")).getMessage());
          em.getTransaction().rollback();
          assertEquals(0, count(source, "job_start_request"));
          assertEquals(0, count(source, "device"));
          assertEquals(0, count(source, "configuration_payload"));
          assertEquals(0, count(source, "job"));
          assertEquals(0, count(source, "job_workflow_event"));
          assertEquals(0, count(source, "job_audit_event"));
          em.clear();
          em.getTransaction().begin();
          var application = service(em, 101, false);
          assertTrue(application.available(101L));
          var start = application.start(101, "serial", "serial");
          int blocker = pid(em);
          var waitingPid = new CompletableFuture<Integer>();
          try (var executor = Executors.newSingleThreadExecutor()) {
            var publication = executor.submit(() -> {
              var other = factory.createEntityManager();
              try {
                other.getTransaction().begin();
                waitingPid.complete(pid(other));
                // Production publication is blocked; simulate its gate and retirement only.
                inject(new ConfigurationVersionDao(), "em", other).lockPublicationGate();
                other.createNativeQuery("UPDATE configuration_version SET status = 'RETIRED' WHERE id = 101").executeUpdate();
                other.getTransaction().commit();
              } finally {
                if (other.getTransaction().isActive()) other.getTransaction().rollback();
                other.close();
              }
              return null;
            });
            try { assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker); }
            finally { em.getTransaction().commit(); }
            publication.get(10, TimeUnit.SECONDS);
          }
          assertNotNull(start.state().cursor());
          assertEquals("START", start.history().getFirst().type());
          assertEquals(1, count(source, "job"));
          assertEquals(1, count(source, "job_workflow_event"));
          try (var c = source.getConnection(); var s = c.createStatement();
              var rows = s.executeQuery("SELECT p.payload FROM job j JOIN configuration_payload p ON p.id = j.configuration_payload_id")) {
            assertTrue(rows.next());
            var snapshot = new ObjectMapper().readTree(rows.getString(1));
            assertEquals(1, snapshot.path("sourceConfigurations").size());
            assertEquals("101", snapshot.path("sourceConfigurations").get(0).path("id").asText());
            assertEquals("check", snapshot.path("sections").get(0).path("rules").get(0).path("ruleId").asText());
          }
          em.clear();
          em.getTransaction().begin();
          var retiredApplication = service(em, 101, false);
          assertFalse(retiredApplication.available(101L));
          assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class,
              () -> retiredApplication.start(101, "rejected", "rejected"));
          em.getTransaction().rollback();
          assertEquals(1, count(source, "job"));
          assertEquals(1, count(source, "device"));
          assertEquals(1, count(source, "job_start_request"));
          em.clear();
          em.getTransaction().begin();
          assertEquals(start.state().snapshot(), service(em, 101, false).read(start.jobId()).state().snapshot());
          em.getTransaction().commit();
          try (var c = source.getConnection(); var s = c.createStatement()) {
            s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (102, 101, 2, 'PUBLISHED', 0, false, false, now(), 101)");
            s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (102, 102, 'check', 'REPLACE', 1, 0, now(), 101)");
            s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (102, 101, 1)");
          }
          em.clear();
          em.getTransaction().begin();
          var next = service(em, 101, false).start(101, "next-device", "next-token");
          var mapper = new ObjectMapper();
          assertEquals("102", mapper.readTree(next.state().snapshot()).path("sourceConfigurations").get(0).path("id").asText());
          assertEquals("101", mapper.readTree(service(em, 101, false).read(start.jobId()).state().snapshot())
              .path("sourceConfigurations").get(0).path("id").asText());
          em.getTransaction().commit();
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
    }
  }

  @Test
  void startReplayAuthorizationAndRollback() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var db = new PostgresTestDatabase(url)) {
      var source = db.source();
      Flyway.configure().dataSource(source).load().migrate();
      db.clearSeedData();
      try (var c = source.getConnection(); var s = c.createStatement()) {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (101, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0), (102, 'other', 'Other', 'other.test', 'other', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (101, 101, 'a@org.test', 'i', 'a', 'ACTIVE'), (102, 101, 'b@org.test', 'i', 'b', 'ACTIVE'), (103, 102, 'c@other.test', 'i', 'c', 'ACTIVE')");
        s.execute("INSERT INTO user_role(user_id, role_name) VALUES (101, 'operator'), (102, 'operator'), (103, 'operator')");
        s.execute("INSERT INTO device_family(id) VALUES (101)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (101, 101)");
        s.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (101, 101, 'ORGANIZATION', 101, 'type', now(), 101), (102, 101, 'ORGANIZATION', 102, 'other', now(), 103)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, type_uses_family, created_at, created_by) VALUES (101, 101, 1, 'PUBLISHED', 0, false, false, false, now(), 101), (102, 102, 1, 'PUBLISHED', 0, false, false, false, now(), 103)");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 101)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (101, 'Check', 'check', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 101, true)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (102, 'Second', 'second', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 101, true)");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (101, 101, 'check', 'REPLACE', 1, 0, now(), 101)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (101, 101, 1)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (101, 102, 2)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        var em = factory.createEntityManager();
        try {
          em.getTransaction().begin();
          assertThrows(IllegalStateException.class, () -> service(em, 101, true).start(101, "rollback", "rollback"));
          em.getTransaction().rollback();
          assertEquals(0, count(source, "job_start_request"));
          assertEquals(0, count(source, "device"));
          assertEquals(0, count(source, "job"));
          assertEquals(0, count(source, "configuration_payload"));
          assertEquals(0, count(source, "job_workflow_event"));
          assertEquals(0, count(source, "job_audit_event"));

          em.clear();
          em.getTransaction().begin();
          var start = service(em, 101, false).start(101, "serial", "serial");
          em.getTransaction().commit();
          assertEquals(1, start.history().size());
          assertEquals("START", start.history().getFirst().type());
          assertNotNull(start.state().cursor());
          assertEquals(1, count(source, "job_audit_event"));

          em.clear();
          em.getTransaction().begin();
          var queueService = service(em, 101, false);
          assertEquals(start.jobId(), queueService.list(0, 1).getFirst().getId());
          assertTrue(queueService.list(1, 1).isEmpty());
          assertEquals(start.jobId(), service(em, 102, false).list(0, 25).getFirst().getId());
          assertTrue(service(em, 103, false).list(0, 25).isEmpty());
          var dao = inject(new JobDao(), "em", em);
          var filter = new nl.saxion.e6.recondition.filter.JobFilter();
          filter.setExecutionState(nl.saxion.e6.recondition.domain.JobExecutionState.ALL);
          assertEquals(0, dao.countQueue(filter, false));
          assertTrue(dao.queue(filter, new nl.saxion.e6.recondition.utils.Cursor(10, 0), false).isEmpty());
          em.createNativeQuery("insert into configuration_payload (created_at, checksum, payload, schema_version, record_version, created_by) select created_at, 'legacy-test', payload, 'legacy', 0, created_by from configuration_payload where id = (select configuration_payload_id from job where id = :id)")
              .setParameter("id", start.jobId()).executeUpdate();
          var legacy1 = dao.allocateId();
          var legacy2 = dao.allocateId();
          var workflow2 = dao.allocateId();
          for (var id : List.of(legacy1, legacy2, workflow2)) {
            em.createNativeQuery("insert into job (id, organization_id, device_id, operator_id, configuration_payload_id, status, action_revision, created_at, record_version, workflow_write_count) select :newId, organization_id, device_id, operator_id, case when :legacy then (select id from configuration_payload where checksum = 'legacy-test') else configuration_payload_id end, status, action_revision, created_at, 0, 0 from job where id = :id")
                .setParameter("newId", id).setParameter("legacy", !id.equals(workflow2)).setParameter("id", start.jobId()).executeUpdate();
          }
          em.clear();
          assertEquals(2, dao.countQueue(filter, false));
          assertEquals(Set.of(start.jobId(), workflow2), service(em, 102, false).list(0, 25).stream()
              .map(nl.saxion.e6.recondition.domain.entity.Job::getId).collect(java.util.stream.Collectors.toSet()));
          var firstLegacy = (nl.saxion.e6.recondition.domain.entity.Job) dao.queue(filter, new nl.saxion.e6.recondition.utils.Cursor(1, 0), false).getFirst()[0];
          var secondLegacy = (nl.saxion.e6.recondition.domain.entity.Job) dao.queue(filter, new nl.saxion.e6.recondition.utils.Cursor(1, 1), false).getFirst()[0];
          assertEquals(Set.of(legacy1, legacy2), Set.of(firstLegacy.getId(), secondLegacy.getId()));
          assertEquals(Set.of(start.jobId(), workflow2), Set.of(queueService.list(0, 1).getFirst().getId(), queueService.list(1, 1).getFirst().getId()));
          var foreign = pinnedJob(em, 103, "foreign", "foreign", false);
          em.createNativeQuery("insert into user_role(user_id, role_name) values (103, 'administrator')").executeUpdate();
          em.flush();
          em.clear();
          var admin = service(em, 103, false);
          assertEquals(Set.of(start.jobId(), workflow2, foreign.jobId()), admin.list(0, 25).stream()
              .map(nl.saxion.e6.recondition.domain.entity.Job::getId).collect(java.util.stream.Collectors.toSet()));
          assertEquals(Set.of(start.jobId(), workflow2, foreign.jobId()), Set.of(
              admin.list(0, 1).getFirst().getId(), admin.list(1, 1).getFirst().getId(), admin.list(2, 1).getFirst().getId()));
          assertTrue(admin.list(3, 1).isEmpty());
          em.createNativeQuery("delete from job_workflow_state where job_id = :id").setParameter("id", start.jobId()).executeUpdate();
          em.createNativeQuery("update job set workflow_write_count = 0 where id = :id").setParameter("id", start.jobId()).executeUpdate();
          em.clear();
          assertEquals(2, dao.countQueue(filter, false));
          assertEquals(Set.of(start.jobId(), workflow2), Set.of(queueService.list(0, 1).getFirst().getId(), queueService.list(1, 1).getFirst().getId()));
          em.createNativeQuery("update job set configuration_payload_id = (select id from configuration_payload where checksum = 'legacy-test') where id = :id")
              .setParameter("id", start.jobId()).executeUpdate();
          em.clear();
          assertEquals(2, dao.countQueue(filter, false));
          assertEquals(Set.of(start.jobId(), workflow2), Set.of(queueService.list(0, 1).getFirst().getId(), queueService.list(1, 1).getFirst().getId()));
          em.getTransaction().rollback();

          em.clear();
          em.getTransaction().begin();
          var loaded = service(em, 101, false).read(start.jobId());
          assertEquals(start.state(), loaded.state());
          assertEquals(start.history(), loaded.history());
          assertEquals(start.jobId(), service(em, 102, false).read(start.jobId()).jobId());
          assertThrows(ForbiddenException.class, () -> service(em, 103, false).read(start.jobId()));
          assertThrows(ForbiddenException.class, () -> service(em, 102, false).answer(start.jobId(), start.state().revision(), start.state().cursor(), WorkflowOutcome.Answer.PASS));
          assertThrows(ForbiddenException.class, () -> service(em, 103, false).answer(start.jobId(), start.state().revision(), start.state().cursor(), WorkflowOutcome.Answer.PASS));
          em.getTransaction().rollback();

          em.clear();
          em.getTransaction().begin();
          assertThrows(IllegalStateException.class, () -> service(em, 101, true).answer(start.jobId(), start.state().revision(), start.state().cursor(), WorkflowOutcome.Answer.PASS));
          em.getTransaction().rollback();
          assertEquals(1, count(source, "job_workflow_event"));
          assertEquals(0, count(source, "job_workflow_rule_answer"));
          assertEquals(1, count(source, "job_audit_event"));

          em.clear();
          em.getTransaction().begin();
          var result = service(em, 101, false).answer(start.jobId(), start.state().revision(), start.state().cursor(), WorkflowOutcome.Answer.PASS);
          int blocker = pid(em);
          var answerPid = new CompletableFuture<Integer>();
          try (var executor = Executors.newFixedThreadPool(2)) {
            var stale = executor.submit(() -> {
              var other = factory.createEntityManager();
              try {
                other.getTransaction().begin();
                var competing = service(other, 101, false);
                answerPid.complete(pid(other));
                assertThrows(OptimisticLockException.class, () -> competing.answer(start.jobId(), start.state().revision(), start.state().cursor(), WorkflowOutcome.Answer.PASS));
                other.getTransaction().rollback();
              } finally {
                if (other.getTransaction().isActive()) other.getTransaction().rollback();
                other.close();
              }
              return null;
            });
            try {
              assertBlockedBy(source, answerPid.get(10, TimeUnit.SECONDS), blocker);
            } catch (Throwable failure) {
              em.getTransaction().commit();
              throw failure;
            }
            var child = executor.submit(() -> {
              var other = factory.createEntityManager();
              try {
                other.getTransaction().begin();
                var legacy = legacyAudit(other);
                var error = assertThrows(jakarta.ws.rs.ForbiddenException.class,
                     () -> legacy.append(start.jobId().toString(), new JobAuditService.EventInput("legacy", "LEGACY", "detail")));
                assertEquals(403, error.getResponse().getStatus());
                other.getTransaction().rollback();
              } finally {
                if (other.getTransaction().isActive()) other.getTransaction().rollback();
                other.close();
              }
              return null;
            });
            try {
              assertThrows(TimeoutException.class, () -> stale.get(200, TimeUnit.MILLISECONDS));
              child.get(10, TimeUnit.SECONDS);
            } finally {
              em.getTransaction().commit();
            }
            stale.get(10, TimeUnit.SECONDS);
            child.get(10, TimeUnit.SECONDS);
          }
          assertEquals(2, result.history().size());
          assertEquals("ANSWER", result.history().getLast().type());
          assertEquals(WorkflowOutcome.Answer.PASS, result.history().getLast().outcomes().getFirst().answer());
          assertEquals(start.state().snapshot(), result.state().snapshot());
          assertTrue(result.state().revision() > start.state().revision());
          assertEquals(2, count(source, "job_audit_event"));
          em.clear();
          em.getTransaction().begin();
          var staleService = service(em, 101, false);
          assertThrows(OptimisticLockException.class, () -> staleService.answer(start.jobId(), start.state().revision(), start.state().cursor(), WorkflowOutcome.Answer.PASS));
          em.getTransaction().rollback();
          var restarted = factory.createEntityManager();
          try {
            restarted.getTransaction().begin();
            var replayed = service(restarted, 101, false).answer(start.jobId(), result.state().revision(), result.state().cursor(), WorkflowOutcome.Answer.PASS);
            restarted.getTransaction().commit();
            assertEquals(3, replayed.history().size());
            assertEquals(result.history().getLast().outcomes(), replayed.history().get(1).outcomes());
            assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle.COMPLETED, replayed.state().lifecycle());
            assertEquals(start.state().snapshot(), replayed.state().snapshot());
            assertEquals(2, count(source, "job_workflow_rule_answer"));
            assertEquals(3, count(source, "job_audit_event"));
          } finally {
            if (restarted.getTransaction().isActive()) restarted.getTransaction().rollback();
            restarted.close();
          }
          em.clear();
          em.getTransaction().begin();
          var terminal = recorder(em);
          var completed = em.find(nl.saxion.e6.recondition.domain.entity.Job.class, start.jobId());
          terminal.record(start.jobId(), 101, completed.getVersion(), "i", "a", new IllegalStateException("terminal error"));
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          assertEquals(nl.saxion.e6.recondition.domain.JobStatus.COMPLETED, em.find(nl.saxion.e6.recondition.domain.entity.Job.class, start.jobId()).getStatus());
          var fresh = pinnedJob(em, 101, "failure-test", "failure-test", false);
          var changed = pinnedJob(em, 101, "changed-test", "changed-test", false);
          var missing = pinnedJob(em, 101, "missing-state-test", "missing-state-test", false);
          var corrupt = pinnedJob(em, 101, "corrupt-history-test", "corrupt-history-test", false);
          em.getTransaction().commit();

          em.clear();
          em.getTransaction().begin();
          em.createNativeQuery("delete from job_workflow_state where job_id = :job")
              .setParameter("job", missing.jobId()).executeUpdate();
          em.createNativeQuery("insert into job_workflow_event (job_id, event_type) values (:job, 'ANSWER')")
              .setParameter("job", corrupt.jobId()).executeUpdate();
          em.getTransaction().commit();
          for (var broken : java.util.List.of(missing, corrupt)) {
            em.clear();
            em.getTransaction().begin();
            var before = em.find(nl.saxion.e6.recondition.domain.entity.Job.class, broken.jobId());
            var guard = inject(new JobAuthorization(), "jobs", inject(new JobDao(), "em", em));
            assertThrows(jakarta.ws.rs.ClientErrorException.class, () -> guard.requireLegacyJob(before));
            recorder(em).record(broken.jobId(), 101, broken.state().revision(), "i", "a",
                new IllegalStateException("original broken-state error"));
            em.getTransaction().commit();
            em.clear();
            em.getTransaction().begin();
            var brokenJob = em.find(nl.saxion.e6.recondition.domain.entity.Job.class, broken.jobId());
            assertEquals(nl.saxion.e6.recondition.domain.JobStatus.FAILED, brokenJob.getStatus());
            assertEquals(new ObjectMapper().writeValueAsString(broken.state().cursor()), brokenJob.getCursor());
            assertTrue(brokenJob.getVersion() > broken.state().revision());
            var authorization = inject(new JobAuthorization(), "jobs", inject(new JobDao(), "em", em));
            assertThrows(jakarta.ws.rs.ClientErrorException.class, () -> authorization.requireLegacyJob(brokenJob));
             assertTrue(inject(new JobAuditDao(), "em", em).list(broken.jobId(), 101).stream()
                .anyMatch(a -> a.getDetail().contains("original broken-state error")
                    && a.getDetail().contains("\"next\":\"FAILED\"")));
            assertTrue(runtime(em).readEvents(broken.jobId(), 101).stream().noneMatch(e -> e.type().equals("FAILURE")));
            if (broken == missing) assertTrue(runtime(em).readState(broken.jobId(), 101).isEmpty());
            else assertEquals(broken.state().lifecycle(), runtime(em).readState(broken.jobId(), 101).orElseThrow().lifecycle());
            em.getTransaction().commit();
          }

          em.clear();
          em.getTransaction().begin();
          var advanced = service(em, 101, false).answer(changed.jobId(), changed.state().revision(), changed.state().cursor(), WorkflowOutcome.Answer.PASS);
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          recorder(em).record(changed.jobId(), 101, changed.state().revision(), "i", "a", new IllegalStateException("changed error"));
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          var preserved = runtime(em).readState(changed.jobId(), 101).orElseThrow();
          assertEquals(advanced.state().lifecycle(), preserved.lifecycle());
          assertEquals(advanced.state().cursor(), preserved.cursor());
          assertTrue(preserved.revision() > advanced.state().revision());
          assertEquals(2, runtime(em).readEvents(changed.jobId(), 101).size());
           assertTrue(inject(new JobAuditDao(), "em", em).list(changed.jobId(), 101).stream().anyMatch(a -> a.getDetail().contains("changed error")));
          em.getTransaction().commit();

          em.clear();
          em.getTransaction().begin();
          assertThrows(IllegalStateException.class, () -> service(em, 101, true).answer(fresh.jobId(), fresh.state().revision(), fresh.state().cursor(), WorkflowOutcome.Answer.PASS));
          em.getTransaction().rollback();
          em.clear();
          em.getTransaction().begin();
          recorder(em).record(fresh.jobId(), 101, fresh.state().revision(), "i", "a", new IllegalStateException("original failure"));
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          assertEquals(nl.saxion.e6.recondition.domain.JobStatus.FAILED, em.find(nl.saxion.e6.recondition.domain.entity.Job.class, fresh.jobId()).getStatus());
          var state = runtime(em).readState(fresh.jobId(), 101).orElseThrow();
          assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle.FAILED, state.lifecycle());
          assertEquals(fresh.state().cursor(), state.cursor());
          assertTrue(state.revision() > fresh.state().revision());
          assertEquals(java.util.List.of("START", "FAILURE"), runtime(em).readEvents(fresh.jobId(), 101).stream().map(JobWorkflowPersistence.Event::type).toList());
           assertTrue(inject(new JobAuditDao(), "em", em).list(fresh.jobId(), 101).stream().anyMatch(a -> a.getDetail().contains("original failure")));
          em.getTransaction().commit();

          em.clear();
          em.getTransaction().begin();
          var escalatedJob = pinnedJob(em, 101, "escalated-fail-device", "escalated-fail-token", false);
          var escalatedResult = service(em, 101, false).answer(escalatedJob.jobId(), escalatedJob.state().revision(),
              escalatedJob.state().cursor(), WorkflowOutcome.Answer.FAIL);
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          var escalatedEntity = em.find(nl.saxion.e6.recondition.domain.entity.Job.class, escalatedJob.jobId());
          assertEquals(nl.saxion.e6.recondition.domain.JobStatus.ESCALATED, escalatedEntity.getStatus());
          assertNotNull(escalatedEntity.getEscalationContext());
          recorder(em).record(escalatedJob.jobId(), 101, escalatedResult.state().revision(), "i", "a",
              new IllegalStateException("escalated failure"));
          em.getTransaction().commit();
          em.clear();
          em.getTransaction().begin();
          var failedEscalated = em.find(nl.saxion.e6.recondition.domain.entity.Job.class, escalatedJob.jobId());
          assertEquals(nl.saxion.e6.recondition.domain.JobStatus.FAILED, failedEscalated.getStatus());
          assertNull(failedEscalated.getEscalationContext());
          var failedEscalatedState = runtime(em).readState(escalatedJob.jobId(), 101).orElseThrow();
          assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle.FAILED, failedEscalatedState.lifecycle());
          assertTrue(inject(new JobAuditDao(), "em", em).list(escalatedJob.jobId(), 101).stream()
              .anyMatch(a -> a.getDetail().contains("escalated failure") && a.getDetail().contains("\"previous\":\"ESCALATED\"")));
          em.getTransaction().commit();
          idempotentStarts(factory, em, source);
          assistanceRequests(factory, em, source);
          reviewDecisions(factory, em, source);
          undoClosedJob(factory, em, source);
          justifiedTermination(factory, em, source);
          manualHandover(factory, em, source);
          goBack(factory, em, source);
          resourceResponses(em);
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
    }
  }

  private static void justifiedTermination(jakarta.persistence.EntityManagerFactory factory, EntityManager em,
      javax.sql.DataSource source) throws Exception {
    em.clear();
    em.getTransaction().begin();
    var started = pinnedJob(em, 101, "terminate-device", "terminate-token", false);
    var answered = service(em, 101, false).answer(started.jobId(), started.state().revision(),
        started.state().cursor(), WorkflowOutcome.Answer.PASS);
    var operator = new JobWorkflowAnswerOrchestrator(); operator.service = service(em, 101, false);
    operator.recorder = mock(JobWorkflowFailureRecorder.class);
    var escalated = operator.command(started.jobId(), answered.state().revision(), answered.state().cursor(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.TECH_REVIEW);
    em.getTransaction().commit();
    int events = count(source, "job_workflow_event");
    int audits = count(source, "job_audit_event");

    em.clear();
    em.getTransaction().begin();
    var technician = new JobWorkflowAnswerOrchestrator(); technician.service = service(em, 102, false);
    technician.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(OptimisticLockException.class, () -> technician.terminate(started.jobId(), answered.state().revision(),
        escalated.state().cursor(), "cannot proceed"));
    var foreign = new JobWorkflowAnswerOrchestrator(); foreign.service = service(em, 103, false);
    foreign.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(ForbiddenException.class, () -> foreign.terminate(started.jobId(), escalated.state().revision(),
        escalated.state().cursor(), "cannot proceed"));
    em.getTransaction().rollback();

    em.clear();
    em.getTransaction().begin();
    var failing = new JobWorkflowAnswerOrchestrator(); failing.service = service(em, 102, true);
    failing.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(IllegalStateException.class, () -> failing.terminate(started.jobId(), escalated.state().revision(),
        escalated.state().cursor(), "cannot proceed"));
    em.getTransaction().rollback();
    assertEquals(events, count(source, "job_workflow_event"));
    assertEquals(audits, count(source, "job_audit_event"));

    em.clear();
    em.getTransaction().begin();
    assertEquals(escalated, service(em, 102, false).read(started.jobId()));
    var writer = new JobWorkflowAnswerOrchestrator(); writer.service = service(em, 102, false);
    writer.recorder = mock(JobWorkflowFailureRecorder.class);
    var terminated = writer.terminate(started.jobId(), escalated.state().revision(), escalated.state().cursor(), "cannot proceed");
    int blocker = pid(em);
    var waitingPid = new CompletableFuture<Integer>();
    try (var executor = Executors.newSingleThreadExecutor()) {
      var competing = executor.submit(() -> {
        var other = factory.createEntityManager();
        try {
          other.getTransaction().begin();
          var rival = new JobWorkflowAnswerOrchestrator();
          rival.service = service(other, 102, false);
          rival.recorder = mock(JobWorkflowFailureRecorder.class);
          waitingPid.complete(pid(other));
          assertThrows(OptimisticLockException.class, () -> rival.terminate(started.jobId(),
              escalated.state().revision(), escalated.state().cursor(), "competing termination"));
          verifyNoInteractions(rival.recorder);
        } finally {
          if (other.getTransaction().isActive()) other.getTransaction().rollback();
          other.close();
        }
        return null;
      });
      try { assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker); }
      finally { em.getTransaction().commit(); }
      competing.get(20, TimeUnit.SECONDS);
    }
    assertEquals(events + 1, count(source, "job_workflow_event"));
    assertEquals(audits + 1, count(source, "job_audit_event"));
    var restarted = factory.createEntityManager();
    try {
      restarted.getTransaction().begin();
      var loaded = service(restarted, 102, false).read(started.jobId());
      assertEquals(terminated, loaded);
      assertEquals("TERMINATED", loaded.state().lifecycle().name());
      assertTrue(loaded.state().revision() > escalated.state().revision());
      assertNull(loaded.escalationPriority());
      assertEquals(List.of("START", "ANSWER", "TECH_REVIEW", "TERMINATE"),
          loaded.history().stream().map(JobWorkflowPersistence.Event::type).toList());
      assertEquals(WorkflowOutcome.Answer.PASS, loaded.history().get(1).outcomes().getFirst().answer());
      var audit = inject(new JobAuditDao(), "em", restarted).list(started.jobId(), 101).stream()
          .filter(a -> a.getDetail().contains("cannot proceed")).findFirst().orElseThrow();
      assertEquals("i", audit.getActorIssuer());
      assertEquals("b", audit.getActorSubject());
      restarted.getTransaction().commit();
    } finally {
      if (restarted.getTransaction().isActive()) restarted.getTransaction().rollback();
      restarted.close();
    }
  }

  private static void undoClosedJob(jakarta.persistence.EntityManagerFactory factory, EntityManager em,
      javax.sql.DataSource source) throws Exception {
    var undo = nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.UNDO;
    var resume = nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.RESUME;
    em.clear();
    em.getTransaction().begin();
    var started = pinnedJob(em, 101, "undo-device", "undo-token", false);
    var first = service(em, 101, false).answer(started.jobId(), started.state().revision(),
        started.state().cursor(), WorkflowOutcome.Answer.PASS);
    var closed = service(em, 101, false).answer(started.jobId(), first.state().revision(),
        first.state().cursor(), WorkflowOutcome.Answer.PASS);
    em.getTransaction().commit();
    assertEquals("COMPLETED", closed.state().lifecycle().name());
    int events = count(source, "job_workflow_event");
    int answers = count(source, "job_workflow_rule_answer");
    int audits = count(source, "job_audit_event");

    em.clear();
    em.getTransaction().begin();
    var operator = new JobWorkflowAnswerOrchestrator(); operator.service = service(em, 101, false);
    operator.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(ForbiddenException.class, () -> operator.command(started.jobId(), closed.state().revision(), closed.state().cursor(), undo));
    var foreign = new JobWorkflowAnswerOrchestrator(); foreign.service = service(em, 103, false);
    foreign.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(ForbiddenException.class, () -> foreign.command(started.jobId(), closed.state().revision(), closed.state().cursor(), undo));
    var technician = new JobWorkflowAnswerOrchestrator(); technician.service = service(em, 102, false);
    technician.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(OptimisticLockException.class, () -> technician.command(started.jobId(), first.state().revision(), closed.state().cursor(), undo));
    em.getTransaction().rollback();

    em.clear();
    em.getTransaction().begin();
    var failing = new JobWorkflowAnswerOrchestrator(); failing.service = service(em, 102, true);
    failing.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(IllegalStateException.class, () -> failing.command(started.jobId(), closed.state().revision(), closed.state().cursor(), undo));
    em.getTransaction().rollback();
    assertEquals(events, count(source, "job_workflow_event"));
    assertEquals(answers, count(source, "job_workflow_rule_answer"));
    assertEquals(audits, count(source, "job_audit_event"));

    em.clear();
    em.getTransaction().begin();
    assertEquals(closed, service(em, 102, false).read(started.jobId()));
    var writer = new JobWorkflowAnswerOrchestrator(); writer.service = service(em, 102, false);
    writer.recorder = mock(JobWorkflowFailureRecorder.class);
    var held = writer.command(started.jobId(), closed.state().revision(), closed.state().cursor(), undo);
    int blocker = pid(em);
    var waitingPid = new CompletableFuture<Integer>();
    try (var executor = Executors.newSingleThreadExecutor()) {
      var competing = executor.submit(() -> {
        var other = factory.createEntityManager();
        try {
          other.getTransaction().begin();
          var rival = new JobWorkflowAnswerOrchestrator();
          rival.service = service(other, 102, false);
          rival.recorder = mock(JobWorkflowFailureRecorder.class);
          waitingPid.complete(pid(other));
          assertThrows(OptimisticLockException.class, () -> rival.command(started.jobId(),
              closed.state().revision(), closed.state().cursor(), undo));
          verifyNoInteractions(rival.recorder);
        } finally {
          if (other.getTransaction().isActive()) other.getTransaction().rollback();
          other.close();
        }
        return null;
      });
      try { assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker); }
      finally { em.getTransaction().commit(); }
      competing.get(20, TimeUnit.SECONDS);
    }
    assertEquals(events + 1, count(source, "job_workflow_event"));
    assertEquals(answers, count(source, "job_workflow_rule_answer"));
    assertEquals(audits + 1, count(source, "job_audit_event"));

    var restarted = factory.createEntityManager();
    try {
      restarted.getTransaction().begin();
      var loaded = service(restarted, 102, false).read(started.jobId());
      assertEquals(held, loaded);
      assertEquals("ON_HOLD", loaded.state().lifecycle().name());
      assertEquals(closed.state().cursor(), loaded.state().cursor());
      assertTrue(loaded.state().revision() > closed.state().revision());
      assertEquals(List.of("START", "ANSWER", "ANSWER", "UNDO"), loaded.history().stream().map(JobWorkflowPersistence.Event::type).toList());
      assertEquals(List.of(closed.state().cursor()), loaded.history().getLast().invalidation().rules());
      assertEquals(WorkflowOutcome.Answer.PASS, loaded.history().get(2).outcomes().getFirst().answer());
      var audit = inject(new JobAuditDao(), "em", restarted).list(started.jobId(), 101).stream()
          .filter(a -> a.getEventType().equals("WORKFLOW_UNDO")).findFirst().orElseThrow();
      assertEquals("i", audit.getActorIssuer());
      assertEquals("b", audit.getActorSubject());
      var adapter = new nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration(
          new ObjectMapper().readValue(loaded.state().snapshot(), nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.class));
      assertEquals(1, JobWorkflowPersistence.replay(adapter, loaded.history(), loaded.state()).outcomes().getFirst().size());
      var resumer = new JobWorkflowAnswerOrchestrator(); resumer.service = service(restarted, 101, false);
      resumer.recorder = mock(JobWorkflowFailureRecorder.class);
      var resumed = resumer.command(started.jobId(), loaded.state().revision(), loaded.state().cursor(), resume);
      assertEquals("IN_PROGRESS", resumed.state().lifecycle().name());
      assertEquals(started.state().cursor(), resumed.state().cursor());
      assertEquals(List.of(started.state().cursor()), resumed.history().getLast().invalidation().rules());
      assertEquals(101L, restarted.find(nl.saxion.e6.recondition.domain.entity.Job.class, started.jobId()).getOperatorId());
      restarted.getTransaction().commit();
    } finally {
      if (restarted.getTransaction().isActive()) restarted.getTransaction().rollback();
      restarted.close();
    }
  }

  private static void goBack(jakarta.persistence.EntityManagerFactory factory, EntityManager em,
      javax.sql.DataSource source) throws Exception {
    var command = nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.GO_BACK;
    em.clear();
    em.getTransaction().begin();
    var started = pinnedJob(em, 101, "back-device", "back-token", false);
    var answered = service(em, 101, false).answer(started.jobId(), started.state().revision(),
        started.state().cursor(), WorkflowOutcome.Answer.PASS);
    em.getTransaction().commit();

    int eventsBefore = count(source, "job_workflow_event");
    int auditsBefore = count(source, "job_audit_event");
    em.clear();
    em.getTransaction().begin();
    var failing = new JobWorkflowAnswerOrchestrator();
    failing.service = service(em, 101, true);
    failing.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(IllegalStateException.class, () -> failing.command(started.jobId(), answered.state().revision(),
        answered.state().cursor(), command));
    em.getTransaction().rollback();
    assertEquals(eventsBefore, count(source, "job_workflow_event"));
    assertEquals(auditsBefore, count(source, "job_audit_event"));

    em.clear();
    em.getTransaction().begin();
    var writer = new JobWorkflowAnswerOrchestrator();
    writer.service = service(em, 101, false);
    writer.recorder = mock(JobWorkflowFailureRecorder.class);
    var back = writer.command(started.jobId(), answered.state().revision(), answered.state().cursor(), command);
    int blocker = pid(em);
    var waitingPid = new CompletableFuture<Integer>();
    try (var executor = Executors.newSingleThreadExecutor()) {
      var competing = executor.submit(() -> {
        var other = factory.createEntityManager();
        try {
          other.getTransaction().begin();
          var application = service(other, 101, false);
          waitingPid.complete(pid(other));
          assertThrows(OptimisticLockException.class, () -> application.answer(started.jobId(),
              answered.state().revision(), answered.state().cursor(), WorkflowOutcome.Answer.PASS));
        } finally {
          if (other.getTransaction().isActive()) other.getTransaction().rollback();
          other.close();
        }
        return null;
      });
      try { assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker); }
      finally { em.getTransaction().commit(); }
      competing.get(20, TimeUnit.SECONDS);
    }
    em.clear();
    em.getTransaction().begin();
    var reloaded = service(em, 101, false).read(started.jobId());
    assertEquals(started.state().cursor(), reloaded.state().cursor());
    assertEquals(answered.state().snapshot(), reloaded.state().snapshot());
    assertEquals(List.of("START", "ANSWER", "GO_BACK"), reloaded.history().stream().map(JobWorkflowPersistence.Event::type).toList());
    assertEquals(answered.state().cursor(), reloaded.history().getLast().cursor());
    assertEquals(List.of(started.state().cursor()), reloaded.history().getLast().invalidation().rules());
    assertTrue(inject(new JobAuditDao(), "em", em).list(started.jobId(), 101).stream()
        .anyMatch(a -> a.getEventType().equals("WORKFLOW_GO_BACK")));
    var adapter = new nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration(
        new ObjectMapper().readValue(back.state().snapshot(), nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.class));
    assertEquals(List.of(), JobWorkflowPersistence.replay(adapter, reloaded.history(), reloaded.state()).outcomes().getFirst());
    var again = new JobWorkflowAnswerOrchestrator();
    again.service = service(em, 101, false); again.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> again.command(started.jobId(),
        reloaded.state().revision(), reloaded.state().cursor(), command));
    verifyNoInteractions(again.recorder);
    em.getTransaction().commit();
  }

  private static void manualHandover(jakarta.persistence.EntityManagerFactory factory, EntityManager em,
      javax.sql.DataSource source) throws Exception {
    var hold = nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.HOLD;
    var resume = nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.RESUME;
    em.clear();
    em.getTransaction().begin();
    var started = pinnedJob(em, 101, "handover-device", "handover-token", false);
    var answered = service(em, 101, false).answer(started.jobId(), started.state().revision(),
        started.state().cursor(), WorkflowOutcome.Answer.PASS);
    em.getTransaction().commit();

    em.clear();
    em.getTransaction().begin();
    var technician = new JobWorkflowAnswerOrchestrator();
    technician.service = service(em, 102, false);
    technician.recorder = mock(JobWorkflowFailureRecorder.class);
    var held = technician.command(started.jobId(), answered.state().revision(), answered.state().cursor(), hold);
    em.getTransaction().commit();
    assertEquals("ON_HOLD", held.state().lifecycle().name());
    assertEquals(answered.state().cursor(), held.state().cursor());

    int eventsBefore = count(source, "job_workflow_event");
    int answersBefore = count(source, "job_workflow_rule_answer");
    int auditsBefore = count(source, "job_audit_event");
    em.clear();
    em.getTransaction().begin();
    var failing = new JobWorkflowAnswerOrchestrator();
    failing.service = service(em, 102, true);
    failing.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(IllegalStateException.class, () -> failing.command(started.jobId(), held.state().revision(),
        held.state().cursor(), resume));
    em.getTransaction().rollback();
    assertEquals(eventsBefore, count(source, "job_workflow_event"));
    assertEquals(answersBefore, count(source, "job_workflow_rule_answer"));
    assertEquals(auditsBefore, count(source, "job_audit_event"));
    em.clear();
    em.getTransaction().begin();
    assertEquals(held, service(em, 101, false).read(started.jobId()));
    assertEquals(101L, em.find(nl.saxion.e6.recondition.domain.entity.Job.class, started.jobId()).getOperatorId());
    em.getTransaction().commit();

    em.clear();
    em.getTransaction().begin();
    var winner = new JobWorkflowAnswerOrchestrator();
    winner.service = service(em, 102, false);
    winner.recorder = mock(JobWorkflowFailureRecorder.class);
    var resumed = winner.command(started.jobId(), held.state().revision(), held.state().cursor(), resume);
    int blocker = pid(em);
    var waitingPid = new CompletableFuture<Integer>();
    try (var executor = Executors.newSingleThreadExecutor()) {
      var competing = executor.submit(() -> {
        var other = factory.createEntityManager();
        try {
          other.getTransaction().begin();
          var rival = new JobWorkflowAnswerOrchestrator();
          rival.service = service(other, 101, false);
          rival.recorder = mock(JobWorkflowFailureRecorder.class);
          waitingPid.complete(pid(other));
          assertThrows(OptimisticLockException.class, () -> rival.command(started.jobId(), held.state().revision(),
              held.state().cursor(), resume));
          verifyNoInteractions(rival.recorder);
        } finally {
          if (other.getTransaction().isActive()) other.getTransaction().rollback();
          other.close();
        }
        return null;
      });
      try { assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker); }
      finally { em.getTransaction().commit(); }
      competing.get(20, TimeUnit.SECONDS);
    }
    assertEquals(eventsBefore + 1, count(source, "job_workflow_event"));
    assertEquals(answersBefore, count(source, "job_workflow_rule_answer"));
    assertEquals(auditsBefore + 1, count(source, "job_audit_event"));

    var restarted = factory.createEntityManager();
    try {
      restarted.getTransaction().begin();
      var reloaded = service(restarted, 102, false).read(started.jobId());
      assertEquals(resumed, reloaded);
      assertEquals("IN_PROGRESS", reloaded.state().lifecycle().name());
      assertEquals(started.state().cursor(), reloaded.state().cursor());
      assertEquals(started.state().snapshot(), reloaded.state().snapshot());
      assertEquals(List.of("START", "ANSWER", "HOLD", "RESUME"),
          reloaded.history().stream().map(JobWorkflowPersistence.Event::type).toList());
      assertEquals(List.of(started.state().cursor()), reloaded.history().getLast().invalidation().rules());
      assertEquals(WorkflowOutcome.Answer.PASS, reloaded.history().get(1).outcomes().getFirst().answer());
      assertEquals(102L, restarted.find(nl.saxion.e6.recondition.domain.entity.Job.class, started.jobId()).getOperatorId());
      assertThrows(ForbiddenException.class, () -> service(restarted, 101, false).answer(started.jobId(),
          reloaded.state().revision(), reloaded.state().cursor(), WorkflowOutcome.Answer.PASS));
      var repeated = service(restarted, 102, false).answer(started.jobId(), reloaded.state().revision(),
          reloaded.state().cursor(), WorkflowOutcome.Answer.PASS);
      restarted.getTransaction().commit();
      assertEquals(answered.state().cursor(), repeated.state().cursor());
    } finally {
      if (restarted.getTransaction().isActive()) restarted.getTransaction().rollback();
      restarted.close();
    }
  }

  private static void reviewDecisions(jakarta.persistence.EntityManagerFactory factory, EntityManager em,
      javax.sql.DataSource source) throws Exception {
    em.clear();
    em.getTransaction().begin();
    em.createNativeQuery("insert into user_role(user_id, role_name) values (102, 'technician')").executeUpdate();
    em.createNativeQuery("insert into user_role(user_id, role_name) values (103, 'administrator')").executeUpdate();
    em.createNativeQuery("update rule set safety_priority = 'URGENT' where id = 101").executeUpdate();
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
    var started = pinnedJob(em, 101, "review-device", "review-token", false);
    em.getTransaction().commit();
    int eventsBefore = count(source, "job_workflow_event");
    int answersBefore = count(source, "job_workflow_rule_answer");
    int auditsBefore = count(source, "job_audit_event");
    for (long actor : new long[] {102, 103}) {
      em.clear();
      em.getTransaction().begin();
      var denied = new JobWorkflowAnswerOrchestrator();
      denied.service = service(em, actor, false);
      denied.recorder = mock(JobWorkflowFailureRecorder.class);
      assertThrows(ForbiddenException.class, () -> denied.answer(started.jobId(), started.state().revision(),
          started.state().cursor(), WorkflowOutcome.Answer.PASS));
      assertThrows(ForbiddenException.class, () -> denied.command(started.jobId(), started.state().revision(),
          started.state().cursor(), nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.TECH_REVIEW));
      verifyNoInteractions(denied.recorder);
      em.getTransaction().commit();
    }
    assertEquals(eventsBefore, count(source, "job_workflow_event"));
    assertEquals(answersBefore, count(source, "job_workflow_rule_answer"));
    assertEquals(auditsBefore, count(source, "job_audit_event"));
    em.clear();
    em.getTransaction().begin();
    assertEquals(started, service(em, 101, false).read(started.jobId()));
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
    em.createNativeQuery("update rule set safety_priority = 'NORMAL' where id = 101").executeUpdate();
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
    var escalated = service(em, 101, false).answer(started.jobId(), started.state().revision(),
        started.state().cursor(), WorkflowOutcome.Answer.FAIL);
    em.getTransaction().commit();
    assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Priority.URGENT, escalated.escalationPriority());

    eventsBefore = count(source, "job_workflow_event");
    answersBefore = count(source, "job_workflow_rule_answer");
    auditsBefore = count(source, "job_audit_event");
    for (long actor : new long[] {101, 103}) {
      em.clear();
      em.getTransaction().begin();
      var denied = new JobWorkflowAnswerOrchestrator();
      denied.service = service(em, actor, false);
      denied.recorder = mock(JobWorkflowFailureRecorder.class);
      assertThrows(ForbiddenException.class, () -> denied.review(started.jobId(), escalated.state().revision(),
          nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.RESUME, "denied"));
      verifyNoInteractions(denied.recorder);
      em.getTransaction().commit();
    }
    assertEquals(eventsBefore, count(source, "job_workflow_event"));
    assertEquals(answersBefore, count(source, "job_workflow_rule_answer"));
    assertEquals(auditsBefore, count(source, "job_audit_event"));
    em.clear();
    em.getTransaction().begin();
    assertEquals(escalated, service(em, 101, false).read(started.jobId()));
    em.getTransaction().commit();

    em.clear();
    em.getTransaction().begin();
    var failing = new JobWorkflowAnswerOrchestrator();
    failing.service = service(em, 102, true);
    failing.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(IllegalStateException.class, () -> failing.review(started.jobId(), escalated.state().revision(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.RESUME, "retry"));
    em.getTransaction().rollback();
    em.clear();
    em.getTransaction().begin();
    var afterRollback = service(em, 102, false).read(started.jobId());
    assertEquals(escalated.state(), afterRollback.state());
    assertEquals(escalated.history(), afterRollback.history());
    assertEquals(2, inject(new JobAuditDao(), "em", em).list(started.jobId(), 101).size());
    em.getTransaction().commit();

    em.clear();
    em.getTransaction().begin();
    var reviewer = new JobWorkflowAnswerOrchestrator();
    reviewer.service = service(em, 102, false);
    reviewer.recorder = mock(JobWorkflowFailureRecorder.class);
    var reviewed = reviewer.review(started.jobId(), escalated.state().revision(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.RESUME, "retry");
    int blocker = pid(em);
    var waitingPid = new CompletableFuture<Integer>();
    try (var executor = Executors.newSingleThreadExecutor()) {
      var competing = executor.submit(() -> {
        var other = factory.createEntityManager();
        try {
          other.getTransaction().begin();
          var rival = new JobWorkflowAnswerOrchestrator();
          rival.service = service(other, 102, false);
          rival.recorder = mock(JobWorkflowFailureRecorder.class);
          waitingPid.complete(pid(other));
          assertThrows(OptimisticLockException.class, () -> rival.review(started.jobId(), escalated.state().revision(),
              nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.REPAIR, "competing"));
          verifyNoInteractions(rival.recorder);
        } finally {
          if (other.getTransaction().isActive()) other.getTransaction().rollback();
          other.close();
        }
        return null;
      });
      try {
        assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker);
      } finally {
        em.getTransaction().commit();
      }
      competing.get(10, TimeUnit.SECONDS);
    }
    em.clear();
    em.getTransaction().begin();
    var reloaded = service(em, 102, false).read(started.jobId());
    assertEquals(reviewed.state(), reloaded.state());
    assertEquals(started.state().snapshot(), reloaded.state().snapshot());
    assertEquals("ON_HOLD", reloaded.state().lifecycle().name());
    assertTrue(reloaded.state().revision() > escalated.state().revision());
    assertEquals(List.of("START", "ANSWER", "REVIEW"), reloaded.history().stream().map(JobWorkflowPersistence.Event::type).toList());
    assertEquals(WorkflowOutcome.Answer.FAIL, reloaded.history().get(1).outcomes().getFirst().answer());
    var event = reloaded.history().getLast();
    assertEquals(List.of(started.state().cursor()), event.invalidation().rules());
    assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Priority.URGENT, event.review().priority());
    assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.RESUME, event.review().decision());
    assertEquals("i", event.review().issuer());
    assertEquals("b", event.review().subject());
    assertEquals("retry", event.review().justification());
    var job = em.find(nl.saxion.e6.recondition.domain.entity.Job.class, started.jobId());
    assertEquals(nl.saxion.e6.recondition.domain.JobStatus.ON_HOLD, job.getStatus());
    assertNull(job.getEscalationContext());
    var audits = inject(new JobAuditDao(), "em", em).list(started.jobId(), 101);
    assertEquals(3, audits.size());
    assertTrue(audits.stream().anyMatch(a -> a.getDetail().contains("retry") && a.getDetail().contains("URGENT")));
    var repeat = new JobWorkflowAnswerOrchestrator();
    repeat.service = service(em, 102, false);
    repeat.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class, () -> repeat.review(started.jobId(), reloaded.state().revision(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.RESUME, "again"));
    verifyNoInteractions(repeat.recorder);
    em.getTransaction().rollback();
    em.clear();
    em.getTransaction().begin();
    var repairJob = pinnedJob(em, 101, "repair-device", "repair-token", false);
    var operator = new JobWorkflowAnswerOrchestrator();
    operator.service = service(em, 101, false);
    operator.recorder = mock(JobWorkflowFailureRecorder.class);
    var escalation = operator.command(repairJob.jobId(), repairJob.state().revision(), repairJob.state().cursor(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.TECH_REVIEW);
    var technician = new JobWorkflowAnswerOrchestrator();
    technician.service = service(em, 102, false);
    technician.recorder = mock(JobWorkflowFailureRecorder.class);
    var repair = technician.review(repairJob.jobId(), escalation.state().revision(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Decision.REPAIR, "repair");
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
    var failedRepair = new JobWorkflowAnswerOrchestrator();
    failedRepair.service = service(em, 102, true);
    failedRepair.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(IllegalStateException.class, () -> failedRepair.repairDecision(repairJob.jobId(), repair.state().revision(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.RepairDecision.REPAIR_DONE, "fixed", Set.of()));
    em.getTransaction().rollback();
    em.clear();
    em.getTransaction().begin();
    technician.service = service(em, 102, false);
    assertEquals(repair.history(), technician.service.read(repairJob.jobId()).history());
    var repaired = technician.repairDecision(repairJob.jobId(), repair.state().revision(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.RepairDecision.REPAIR_DONE, "fixed", Set.of());
    int repairBlocker = pid(em);
    var repairWaitingPid = new CompletableFuture<Integer>();
    try (var executor = Executors.newSingleThreadExecutor()) {
      var competing = executor.submit(() -> {
        var other = factory.createEntityManager();
        try {
          other.getTransaction().begin();
          var rival = new JobWorkflowAnswerOrchestrator();
          rival.service = service(other, 102, false);
          rival.recorder = mock(JobWorkflowFailureRecorder.class);
          repairWaitingPid.complete(pid(other));
          assertThrows(OptimisticLockException.class, () -> rival.repairDecision(repairJob.jobId(), repair.state().revision(),
              nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.RepairDecision.HOLD, "competing", Set.of()));
          verifyNoInteractions(rival.recorder);
        } finally {
          if (other.getTransaction().isActive()) other.getTransaction().rollback();
          other.close();
        }
        return null;
      });
      try {
        assertBlockedBy(source, repairWaitingPid.get(10, TimeUnit.SECONDS), repairBlocker);
      } finally {
        em.getTransaction().commit();
      }
      competing.get(10, TimeUnit.SECONDS);
    }
    em.clear();
    em.getTransaction().begin();
    var persisted = service(em, 101, false).read(repairJob.jobId());
    assertEquals(repaired.state(), persisted.state());
    assertEquals(repaired.history(), persisted.history());
    assertEquals(1, persisted.history().stream().filter(e -> e.type().equals("REPAIR_DECISION")).count());
    assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.RepairDecision.REPAIR_DONE,
        persisted.history().getLast().repairDecision().decision());
    assertEquals("REPAIRED", persisted.state().lifecycle().name());
    assertEquals(repairJob.state().snapshot(), persisted.state().snapshot());
    assertEquals("fixed", persisted.history().getLast().repairDecision().justification());
    assertNull(persisted.history().getLast().review());
    operator.service = service(em, 101, false);
    var resumed = operator.command(repairJob.jobId(), repaired.state().revision(), repaired.state().cursor(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.RESUME);
    assertEquals("IN_PROGRESS", resumed.state().lifecycle().name());
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
    em.createNativeQuery("delete from user_role where user_id = 103 and role_name = 'administrator'").executeUpdate();
    em.getTransaction().commit();
  }

  private static void assistanceRequests(jakarta.persistence.EntityManagerFactory factory, EntityManager em,
      javax.sql.DataSource source) throws Exception {
    em.clear();
    em.getTransaction().begin();
    var started = pinnedJob(em, 101, "assistance-device", "assistance-token", false);
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
    var failing = new JobWorkflowAnswerOrchestrator();
    failing.service = service(em, 101, true);
    failing.recorder = mock(JobWorkflowFailureRecorder.class);
    assertThrows(IllegalStateException.class, () -> failing.command(started.jobId(), started.state().revision(),
        started.state().cursor(), nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.TECH_REVIEW));
    em.getTransaction().rollback();
    em.clear();
    em.getTransaction().begin();
    assertEquals(started.state(), runtime(em).readState(started.jobId(), 101).orElseThrow());
    assertEquals(List.of("START"), runtime(em).readEvents(started.jobId(), 101).stream().map(JobWorkflowPersistence.Event::type).toList());
    var orchestrator = new JobWorkflowAnswerOrchestrator();
    orchestrator.service = service(em, 101, false);
    orchestrator.recorder = mock(JobWorkflowFailureRecorder.class);
    var result = orchestrator.command(started.jobId(), started.state().revision(), started.state().cursor(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.TECH_REVIEW);
    assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Priority.NORMAL, result.escalationPriority());
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
    var reloaded = service(em, 101, false).read(started.jobId());
    assertEquals(started.state().cursor(), reloaded.state().cursor());
    assertTrue(reloaded.state().revision() > started.state().revision());
    assertEquals(List.of("START", "TECH_REVIEW"), reloaded.history().stream().map(JobWorkflowPersistence.Event::type).toList());
    assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Priority.NORMAL, reloaded.escalationPriority());
    assertNull(reloaded.safetyEscalationPriority());
    assertTrue(inject(new JobAuditDao(), "em", em).list(started.jobId(), 101).stream()
        .anyMatch(a -> a.getDetail().contains("NORMAL")));
    em.getTransaction().commit();

    em.clear();
    em.getTransaction().begin();
    var competing = pinnedJob(em, 101, "assistance-race", "assistance-race", false);
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
    var writer = new JobWorkflowAnswerOrchestrator();
    writer.service = service(em, 101, false);
    writer.recorder = mock(JobWorkflowFailureRecorder.class);
    writer.command(competing.jobId(), competing.state().revision(), competing.state().cursor(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Command.TECH_REVIEW);
    int blocker = pid(em);
    var waitingPid = new CompletableFuture<Integer>();
    try (var executor = Executors.newSingleThreadExecutor()) {
      var answer = executor.submit(() -> {
        var other = factory.createEntityManager();
        try {
          other.getTransaction().begin();
          var application = service(other, 101, false);
          waitingPid.complete(pid(other));
          assertThrows(OptimisticLockException.class, () -> application.answer(competing.jobId(),
              competing.state().revision(), competing.state().cursor(), WorkflowOutcome.Answer.PASS));
        } finally {
          if (other.getTransaction().isActive()) other.getTransaction().rollback();
          other.close();
        }
        return null;
      });
      try { assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker); }
      finally { em.getTransaction().commit(); }
      answer.get(20, TimeUnit.SECONDS);
    }
    em.clear();
    em.getTransaction().begin();
    var raced = service(em, 101, false).read(competing.jobId());
    assertEquals(List.of("START", "TECH_REVIEW"), raced.history().stream().map(JobWorkflowPersistence.Event::type).toList());
    assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowExecution.Priority.NORMAL, raced.escalationPriority());
    em.getTransaction().commit();
  }

  private static void idempotentStarts(jakarta.persistence.EntityManagerFactory factory, EntityManager em,
      javax.sql.DataSource source) throws Exception {
    em.clear();
    em.getTransaction().begin();
    assertThrows(IllegalStateException.class, () -> service(em, 101, true).start(101, "retry-device", "retry-token"));
    em.getTransaction().rollback();
    int jobsBefore = count(source, "job");
    int eventsBefore = count(source, "job_workflow_event");
    int auditsBefore = count(source, "job_audit_event");
    em.clear();
    em.getTransaction().begin();
    var started = pinnedJob(em, 101, "retry-device", "retry-token", false);
    int blocker = pid(em);
    var waitingPid = new CompletableFuture<Integer>();
    try (var executor = Executors.newSingleThreadExecutor()) {
      var retry = executor.submit(() -> {
        var other = factory.createEntityManager();
        try {
          other.getTransaction().begin();
          var application = service(other, 101, false);
          waitingPid.complete(pid(other));
          var result = application.start(101, "retry-device", "retry-token");
          other.getTransaction().commit();
          return result;
        } finally {
          if (other.getTransaction().isActive()) other.getTransaction().rollback();
          other.close();
        }
      });
      try { assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker); }
      finally { em.getTransaction().commit(); }
      assertEquals(started, retry.get(20, TimeUnit.SECONDS));
    }
    assertEquals(jobsBefore + 1, count(source, "job"));
    assertEquals(eventsBefore + 1, count(source, "job_workflow_event"));
    assertEquals(auditsBefore + 1, count(source, "job_audit_event"));
    em.clear();
    em.getTransaction().begin();
    assertEquals(started, service(em, 101, false).start(101, "retry-device", "retry-token"));
    assertThrows(JobWorkflowApplicationService.StartConflict.class,
        () -> service(em, 101, false).start(101, "different", "retry-token"));
    assertThrows(JobWorkflowApplicationService.StartConflict.class,
        () -> service(em, 101, false).start(102, "retry-device", "retry-token"));
    em.getTransaction().rollback();
    for (long actor : new long[] {102, 103}) {
      em.clear();
      em.getTransaction().begin();
      var other = pinnedJob(em, actor, "other-" + actor, "retry-token", false);
      assertNotEquals(started.jobId(), other.jobId());
      em.getTransaction().commit();
    }
    try (var c = source.getConnection(); var s = c.prepareStatement("select count(*) from job_start_request where organization_id = 101 and actor_id = 101 and token = 'retry-token'")) {
      try (var rows = s.executeQuery()) { rows.next(); assertEquals(1, rows.getInt(1)); }
    }
  }

  private static void resourceResponses(EntityManager em) throws Exception {
    var resource = new nl.saxion.e6.recondition.resource.v1.WorkflowJobsResource();
    var startRequest = new nl.saxion.e6.recondition.api.v1.model.WorkflowStartRequest()
        .deviceTypeId(101L).deviceIdentifier("resource-test").idempotencyToken("resource-test");
    em.clear();
    em.getTransaction().begin();
    var application = service(em, 101, false);
    inject(resource, "service", application);
    inject(resource, "answers", inject(new JobWorkflowAnswerOrchestrator(), "service", application));
    var pinned = pinnedJob(em, 101, "resource-test", "resource-test", false);
    var response = resource.startWorkflowJob(startRequest);
    assertEquals(201, response.getStatus());
    var started = (nl.saxion.e6.recondition.api.v1.model.WorkflowJobState) response.getEntity();
    assertEquals(em.find(Job.class, pinned.jobId()).getConfigurationPayloadId(), started.getConfigurationPayloadId());
    assertNull(started.getSafetyEscalationPriority());
    em.getTransaction().commit();

    em.clear();
    em.getTransaction().begin();
    application = service(em, 101, false);
    inject(resource, "service", application);
    inject(resource, "answers", inject(new JobWorkflowAnswerOrchestrator(), "service", application));
    var reloaded = (nl.saxion.e6.recondition.api.v1.model.WorkflowJobState) resource.getWorkflowJob(started.getJobId()).getEntity();
    assertEquals(started, reloaded);
    var answer = new nl.saxion.e6.recondition.api.v1.model.WorkflowAnswerRequest()
        .revision(reloaded.getRevision()).cursor(reloaded.getCursor())
        .answer(nl.saxion.e6.recondition.api.v1.model.WorkflowAnswerRequest.AnswerEnum.PASS);
    var answered = (nl.saxion.e6.recondition.api.v1.model.WorkflowJobState) resource.answerWorkflowJob(started.getJobId(), answer).getEntity();
    assertEquals(started.getConfigurationPayloadId(), answered.getConfigurationPayloadId());
    em.getTransaction().commit();

    em.clear();
    em.getTransaction().begin();
    application = service(em, 101, false);
    inject(resource, "service", application);
    inject(resource, "answers", inject(new JobWorkflowAnswerOrchestrator(), "service", application));
    var persisted = (nl.saxion.e6.recondition.api.v1.model.WorkflowJobState) resource.getWorkflowJob(started.getJobId()).getEntity();
    assertEquals(answered, persisted);
    var retried = resource.startWorkflowJob(startRequest);
    assertEquals(201, retried.getStatus());
    assertEquals(persisted, retried.getEntity());
    assertEquals(409, resource.startWorkflowJob(new nl.saxion.e6.recondition.api.v1.model.WorkflowStartRequest()
        .deviceTypeId(101L).deviceIdentifier("different").idempotencyToken("resource-test")).getStatus());
    assertNull(persisted.getSafetyEscalationPriority());
    assertEquals("PASS", persisted.getHistory().getLast().getOutcomes().getFirst().getAnswer().name());
    assertEquals(409, resource.answerWorkflowJob(started.getJobId(), answer).getStatus());
    em.getTransaction().rollback();

    for (long actor : new long[] {102, 103}) {
      em.clear();
      em.getTransaction().begin();
      application = service(em, actor, false);
      inject(resource, "service", application);
      inject(resource, "answers", inject(new JobWorkflowAnswerOrchestrator(), "service", application));
      if (actor == 102) {
        assertEquals(200, resource.getWorkflowJob(started.getJobId()).getStatus());
      } else {
        assertThrows(ForbiddenException.class, () -> resource.getWorkflowJob(started.getJobId()));
      }
      assertThrows(ForbiddenException.class, () -> resource.answerWorkflowJob(started.getJobId(), answer));
      em.getTransaction().rollback();
    }

    for (String priority : java.util.List.of("NORMAL", "URGENT")) {
      em.clear();
      em.getTransaction().begin();
      em.createNativeQuery("update rule set safety_priority = :priority where id = 101")
          .setParameter("priority", priority).executeUpdate();
      em.getTransaction().commit();
      em.clear();
      em.getTransaction().begin();
      application = service(em, 101, false);
      inject(resource, "service", application);
      inject(resource, "answers", inject(new JobWorkflowAnswerOrchestrator(), "service", application));
      pinnedJob(em, 101, "safety-" + priority, "safety-" + priority, false);
      var safetyStart = (nl.saxion.e6.recondition.api.v1.model.WorkflowJobState) resource.startWorkflowJob(
          new nl.saxion.e6.recondition.api.v1.model.WorkflowStartRequest().deviceTypeId(101L)
              .deviceIdentifier("safety-" + priority).idempotencyToken("safety-" + priority)).getEntity();
      assertNull(safetyStart.getSafetyEscalationPriority());
      em.getTransaction().commit();
      em.clear();
      em.getTransaction().begin();
      em.createNativeQuery("update rule set safety_priority = :priority where id = 101")
          .setParameter("priority", priority.equals("NORMAL") ? "URGENT" : "NORMAL").executeUpdate();
      em.getTransaction().commit();
      em.clear();
      em.getTransaction().begin();
      application = service(em, 101, false);
      inject(resource, "service", application);
      inject(resource, "answers", inject(new JobWorkflowAnswerOrchestrator(), "service", application));
      var failure = new nl.saxion.e6.recondition.api.v1.model.WorkflowAnswerRequest()
          .revision(safetyStart.getRevision()).cursor(safetyStart.getCursor())
          .answer(nl.saxion.e6.recondition.api.v1.model.WorkflowAnswerRequest.AnswerEnum.FAIL);
      var escalated = (nl.saxion.e6.recondition.api.v1.model.WorkflowJobState)
          resource.answerWorkflowJob(safetyStart.getJobId(), failure).getEntity();
      assertEquals("ESCALATED", escalated.getLifecycle());
      assertEquals(priority, escalated.getSafetyEscalationPriority().name());
      em.getTransaction().commit();
      em.clear();
      em.getTransaction().begin();
      inject(resource, "service", service(em, 101, false));
      var safetyReload = (nl.saxion.e6.recondition.api.v1.model.WorkflowJobState)
          resource.getWorkflowJob(safetyStart.getJobId()).getEntity();
      assertEquals(escalated, safetyReload);
      assertEquals(priority, safetyReload.getSafetyEscalationPriority().name());
      em.getTransaction().commit();
    }

    em.clear();
    em.getTransaction().begin();
    em.createNativeQuery("update configuration_version set intake_photo_required = true where id = 101").executeUpdate();
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
    var requiredService = service(em, 101, false);
    var requiredStart = requiredService.start(101L, "required-intake", "required-intake");
    assertEquals(1, requiredService.requirements.findOutstandingByJob(requiredStart.jobId()).size());
    em.getTransaction().rollback();
    em.clear();
    em.getTransaction().begin();
    em.createNativeQuery("update configuration_version set intake_photo_required = false where id = 101").executeUpdate();
    em.getTransaction().commit();
    for (var testCase : java.util.List.<String[]>of(
        new String[] {"insert into media_asset(id, media_type, storage_uri) values (101, 'IMAGE', 'test'); insert into rule_media_reference(rule_id, media_asset_id, usage_role) values (101, 101, 'REFERENCE')", "media"})) {
      em.clear();
      em.getTransaction().begin();
      for (String sql : testCase[0].split(";")) em.createNativeQuery(sql).executeUpdate();
      em.getTransaction().commit();
      em.clear();
      em.getTransaction().begin();
      inject(resource, "service", service(em, 101, false));
      var resolver = new WorkflowSnapshotResolver();
      resolver.objectMapper = new ObjectMapper();
      var version = em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, 101L);
      var unsupported = assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(version, null));
      assertTrue(unsupported.getMessage().toLowerCase(java.util.Locale.ROOT).contains(testCase[1]));
      var rejection = resource.startWorkflowJob(
          new nl.saxion.e6.recondition.api.v1.model.WorkflowStartRequest()
              .deviceTypeId(101L).deviceIdentifier("resource-test").idempotencyToken(testCase[1]));
      assertEquals(422, rejection.getStatus());
      assertTrue(rejection.getEntity().toString().toLowerCase(java.util.Locale.ROOT).contains(testCase[1]));
      em.getTransaction().rollback();
      em.clear();
      em.getTransaction().begin();
      em.createNativeQuery("update configuration_version set intake_photo_required = false where id = 101").executeUpdate();
      em.createNativeQuery("delete from rule_media_reference where rule_id = 101").executeUpdate();
      em.getTransaction().commit();
    }
  }

  private static JobWorkflowApplicationService.Result pinnedJob(EntityManager em, long actorId,
      String identifier, String token, boolean organizationOnly) throws Exception {
    var actor = em.find(User.class, actorId);
    var identity = mock(SecurityIdentity.class);
    when(identity.getRealUser()).thenReturn(actor);
    var resolver = new WorkflowSnapshotResolver();
    resolver.objectMapper = new ObjectMapper();
    resolver.payloads = inject(inject(new ConfigurationPayloadDao(), "em", em), "identity", identity);
    var version = em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, 101L);
    var snapshot = resolver.resolveVersions(organizationOnly ? null : version, organizationOnly ? version : null);
    var payload = resolver.persist(snapshot);
    var adapter = new nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration(snapshot);
    var initial = adapter.start();
    var cursor = adapter.identity(initial.cursor());
    var id = inject(new JobDao(), "em", em).allocateId();
    var device = inject(new DeviceDao(), "em", em).register(actor.getOrganization().getId(), identifier, 101);
    var job = new nl.saxion.e6.recondition.domain.entity.Job(id, actor.getOrganization(), device,
        actor, payload, nl.saxion.e6.recondition.domain.JobStatus.valueOf(initial.status().name()), java.time.OffsetDateTime.now());
    job.setCursor(new ObjectMapper().writeValueAsString(cursor));
    inject(new JobDao(), "em", em).save(job);
    runtime(em).write(id, actor.getOrganization().getId(), job.getVersion(), payload.getPayload(),
        nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle.IN_PROGRESS, cursor, "START", List.of(),
        new nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation(List.of()));
    inject(new JobAuditService(), "auditDao", inject(new JobAuditDao(), "em", em))
        .appendHuman(job, actor, "WORKFLOW_STARTED", "{}");
    assertTrue(inject(new JobStartRequestDao(), "em", em).insert(actor.getOrganization().getId(), actorId,
        token, 101, identifier, id));
    return service(em, actorId, false).read(id);
  }

  private static JobWorkflowPersistence runtime(EntityManager em) throws Exception {
    var runtime = new JobWorkflowPersistence();
    var jobs = inject(new JobDao(), "em", em);
    inject(runtime, "jobs", jobs);
    inject(runtime, "revisions", inject(new JobRevisionBoundary(), "jobs", jobs));
    inject(runtime, "states", inject(inject(new JobWorkflowStateDao(), "em", em), "jobs", jobs));
    inject(runtime, "events", inject(new JobWorkflowEventDao(), "em", em));
    inject(runtime, "eventOutcomes", inject(new JobWorkflowRuleAnswerDao(), "em", em));
    inject(runtime, "invalidations", inject(new JobWorkflowInvalidationDao(), "em", em));
    return runtime;
  }

  private static JobWorkflowFailureRecorder recorder(EntityManager em) throws Exception {
    var recorder = new JobWorkflowFailureRecorder();
    recorder.payloads = inject(new ConfigurationPayloadDao(), "em", em);
    recorder.jobs = inject(new JobDao(), "em", em);
    recorder.revisions = inject(new JobRevisionBoundary(), "jobs", recorder.jobs);
    recorder.audits = inject(new JobAuditDao(), "em", em);
    recorder.runtime = runtime(em);
    recorder.json = new ObjectMapper();
    return recorder;
  }

  private static JobAuditService legacyAudit(EntityManager em) throws Exception {
    var jobs = inject(new JobDao(), "em", em);
    var authorization = inject(new JobAuthorization(), "jobs", jobs);
    var token = mock(JsonWebToken.class);
    when(token.getIssuer()).thenReturn("worker");
    when(token.getSubject()).thenReturn("worker");
    var identity = mock(SecurityIdentity.class);
    when(identity.isWorker()).thenReturn(true);
    when(identity.getToken()).thenReturn(token);
    authorization.identity = identity;
    var audit = new JobAuditService();
    inject(audit, "authorization", authorization);
    return inject(audit, "auditDao", inject(new JobAuditDao(), "em", em));
  }

  private static int pid(EntityManager em) {
    return ((Number) em.createNativeQuery("select pg_backend_pid()").getSingleResult()).intValue();
  }

  private static void assertBlockedBy(javax.sql.DataSource source, int waiting, int... blockers) throws Exception {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (System.nanoTime() < deadline) {
      for (int blocker : blockers) {
        try (var c = source.getConnection(); var s = c.prepareStatement("select ? = any(pg_blocking_pids(?))")) {
          s.setInt(1, blocker); s.setInt(2, waiting);
          try (var rows = s.executeQuery()) {
            rows.next();
            if (rows.getBoolean(1)) return;
          }
        }
      }
      Thread.sleep(25);
    }
    fail("transaction did not block on the job lock");
  }

  private static JobWorkflowApplicationService service(EntityManager em, long actorId, boolean failAudit) throws Exception {
    var actor = em.find(User.class, actorId);
    var tokenUser = new User();
    tokenUser.setIssuer(actor.getIssuer()); tokenUser.setSubject(actor.getSubject());
    var org = new Organization(); org.setManagedId(actor.getOrganization().getManagedId());
    tokenUser.setOrganization(org); tokenUser.setRoles(actor.getRoles());
    var token = mock(JsonWebToken.class);
    var identity = mock(SecurityIdentity.class);
    when(identity.getToken()).thenReturn(token);
    when(identity.getRealUser()).thenReturn(actor);
    var mapper = mock(KeycloakJwtUserMapper.class);
    when(mapper.mapToUser(token)).thenReturn(tokenUser);
    var jobs = inject(new JobDao(), "em", em);
    var payloads = inject(inject(new ConfigurationPayloadDao(), "em", em), "identity", identity);
    var resolver = new WorkflowSnapshotResolver();
    resolver.versions = inject(new ConfigurationVersionDao(), "em", em);
    resolver.payloads = payloads;
    resolver.objectMapper = new ObjectMapper();
    var runtime = runtime(em);
    var deviceService = mock(DeviceService.class);
    when(deviceService.findDeviceType(101L)).thenReturn(Optional.of(em.find(DeviceType.class, 101L)));
    var audit = failAudit ? mock(JobAuditService.class) : inject(new JobAuditService(), "auditDao", inject(new JobAuditDao(), "em", em));
    if (failAudit) doThrow(new IllegalStateException("injected failure")).when(audit).appendHuman(any(), any(), anyString(), anyString());
    var service = new JobWorkflowApplicationService();
    service.authorization = new JobAuthorization();
    service.authorization.identity = identity; service.authorization.tokenMapper = mapper;
    service.authorization.users = inject(new UserDao(), "em", em);
    service.jobs = jobs; service.startIdempotency = inject(new JobStartRequestDao(), "em", em);
    service.revisions = inject(new JobRevisionBoundary(), "jobs", jobs);
    service.devices = inject(new DeviceDao(), "em", em); service.deviceService = deviceService;
    service.resolver = resolver; service.runtime = runtime; service.payloads = payloads;
    service.availabilityResolver = new WorkflowAvailabilityChecker();
    service.availabilityResolver.devices = deviceService;
    service.availabilityResolver.organizations = inject(new OrganizationDao(), "em", em);
    service.availabilityResolver.resolver = resolver;
    service.audit = audit; service.json = new ObjectMapper();
    service.requirements = inject(new nl.saxion.e6.recondition.repository.WorkflowEvidenceRequirementDao(), "em", em);
    service.evidence = new WorkflowEvidenceAssociationService();
    service.evidence.associations = inject(new WorkflowEvidenceAssociationDao(), "em", em);
    return service;
  }

  private static int count(javax.sql.DataSource source, String table) throws Exception {
    try (var c = source.getConnection(); var s = c.createStatement(); var rs = s.executeQuery("select count(*) from " + table)) {
      rs.next(); return rs.getInt(1);
    }
  }

  private static <T> T inject(T target, String name, Object value) throws Exception {
    var field = target.getClass().getDeclaredField(name);
    field.setAccessible(true); field.set(target, value); return target;
  }
}