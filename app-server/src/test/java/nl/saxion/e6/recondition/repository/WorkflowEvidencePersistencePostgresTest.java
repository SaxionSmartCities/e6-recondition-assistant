package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import jakarta.persistence.Persistence;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowEvent;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceRequirement;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceWaiver;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceAssociation;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceCorrection;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class WorkflowEvidencePersistencePostgresTest {
  @Test
  void correctionChainIsImmutableAndScoped() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    UUID job = UUID.fromString("00000000-0000-0000-0000-000000000001");
    UUID original = UUID.fromString("00000000-0000-0000-0000-000000000002");
    UUID replacement = UUID.fromString("00000000-0000-0000-0000-000000000003");
    UUID last = UUID.fromString("00000000-0000-0000-0000-000000000004");
    UUID other = UUID.fromString("00000000-0000-0000-0000-000000000005");
    UUID spare = UUID.fromString("00000000-0000-0000-0000-000000000006");
    try (var db = new PostgresTestDatabase(url)) {
      var source = db.source();
      Flyway.configure().dataSource(source).load().migrate();
      try (var c = source.getConnection(); var s = c.createStatement()) {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (987651, 'one', 'One', 'one.test', 'one', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, email, issuer, subject, status, organization_id) VALUES (987651, 'a@one.test', 'issuer', 'subject', 'ACTIVE', 987651)");
        s.execute("INSERT INTO device_family(id) VALUES (987651)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (987651, 987651)");
        s.execute("INSERT INTO device(id, organization_id, identifier, device_type_id) VALUES (987651, 987651, 'one', 987651)");
        s.execute("INSERT INTO configuration_payload(id, payload, schema_version, checksum, record_version, created_at, created_by) VALUES (987651, '{\"formatVersion\":3,\"sourceConfigurations\":[{\"id\":1,\"versionNumber\":1,\"status\":\"PUBLISHED\",\"configurationSet\":{\"id\":1,\"displayName\":\"Test\",\"scopeType\":\"ORGANIZATION\"}}],\"sections\":[]}', 'workflow-snapshot/3', 'evidence', 0, now(), 987651)");
        s.execute("INSERT INTO job(id, organization_id, device_id, operator_id, configuration_payload_id, status, created_at, action_revision) VALUES ('" + job + "', 987651, 987651, 987651, 987651, 'IN_PROGRESS', now(), 0)");
        s.execute("INSERT INTO job_workflow_event(id, job_id, event_type) VALUES (11, '" + job + "', 'ANSWER'), (12, '" + job + "', 'ANSWER')");
        for (UUID id : java.util.List.of(original, replacement, last, other, spare)) {
          s.execute("INSERT INTO staged_workflow_evidence(evidence_id, organization_id, actor_id, job_id, context, content_type, sha256, expected_revision) VALUES ('" + id + "', 987651, 987651, '" + job + "', 'INTAKE', 'image/png', 'hash', 0)");
          s.execute("INSERT INTO workflow_evidence_association(evidence_id, job_id, event_id, context) VALUES ('" + id + "', '" + job + "', " + (id.equals(other) ? 12 : 11) + ", 'INTAKE')");
        }
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        var em = factory.createEntityManager();
        try {
          var dao = new WorkflowEvidenceCorrectionDao();
          dao.em = em;
          assertEquals(original, dao.findCurrentDesignation(original).getEvidence().getId());
          assertTrue(dao.findByOriginal(original).isEmpty());
          em.getTransaction().begin();
          var root = em.getReference(WorkflowEvidenceAssociation.class, original);
          var actor = em.getReference(User.class, 987651L);
          var first = new WorkflowEvidenceCorrection(root, null, em.getReference(WorkflowEvidenceAssociation.class, replacement), actor, "first", OffsetDateTime.now());
          dao.persist(first);
          var second = new WorkflowEvidenceCorrection(root, first, em.getReference(WorkflowEvidenceAssociation.class, last), actor, "second", OffsetDateTime.now());
          dao.persist(second);
          em.getTransaction().commit();
          em.clear();
          assertEquals(last, dao.findCurrentDesignation(original).getEvidence().getId());
          assertEquals(java.util.List.of("first", "second"), dao.findByOriginal(original).stream().map(WorkflowEvidenceCorrection::getReason).toList());
          assertEquals(null, dao.findCurrentDesignation(UUID.randomUUID()));
        } finally { em.close(); }
      }
      try (var c = source.getConnection(); var s = c.createStatement()) {
        assertThrows(Exception.class, () -> s.execute("UPDATE workflow_evidence_correction SET reason = 'changed'"));
        assertThrows(Exception.class, () -> s.execute("DELETE FROM workflow_evidence_correction"));
        assertThrows(Exception.class, () -> s.execute("INSERT INTO workflow_evidence_correction(original_evidence_id, replacement_evidence_id, actor_id, reason) VALUES ('" + original + "', '" + other + "', 987651, 'wrong event')"));
        assertThrows(Exception.class, () -> s.execute("INSERT INTO workflow_evidence_correction(original_evidence_id, replacement_evidence_id, actor_id, reason) VALUES ('" + original + "', '" + spare + "', 987651, ' ' )"));
        assertThrows(Exception.class, () -> s.execute("INSERT INTO workflow_evidence_correction(original_evidence_id, previous_id, replacement_evidence_id, actor_id, reason) SELECT original_evidence_id, id, '" + spare + "', 987651, 'branch' FROM workflow_evidence_correction WHERE previous_id IS NULL"));
        assertThrows(Exception.class, () -> s.execute("INSERT INTO workflow_evidence_correction(original_evidence_id, replacement_evidence_id, actor_id, reason) VALUES ('" + original + "', '" + spare + "', 987651, 'second root')"));
      }
    }
  }
  @Test
  void persistsScopedRequirementsAndImmutableWaivers() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    UUID job = UUID.fromString("00000000-0000-0000-0000-000000000001");
    try (var db = new PostgresTestDatabase(url)) {
      var source = db.source();
      Flyway.configure().dataSource(source).load().migrate();
      try (var c = source.getConnection(); var s = c.createStatement()) {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (987651, 'one', 'One', 'one.test', 'one', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, email, issuer, subject, status, organization_id) VALUES (987651, 'a@one.test', 'issuer', 'subject', 'ACTIVE', 987651)");
        s.execute("INSERT INTO device_family(id) VALUES (987651)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (987651, 987651)");
        s.execute("INSERT INTO device(id, organization_id, identifier, device_type_id) VALUES (987651, 987651, 'one', 987651)");
        s.execute("INSERT INTO configuration_payload(id, payload, schema_version, checksum, record_version, created_at, created_by) VALUES (987651, '{\"formatVersion\":3,\"sourceConfigurations\":[{\"id\":1,\"versionNumber\":1,\"status\":\"PUBLISHED\",\"configurationSet\":{\"id\":1,\"displayName\":\"Test\",\"scopeType\":\"ORGANIZATION\"}}],\"sections\":[]}', 'workflow-snapshot/3', 'evidence', 0, now(), 987651)");
        s.execute("INSERT INTO job(id, organization_id, device_id, operator_id, configuration_payload_id, status, created_at, action_revision) VALUES ('" + job + "', 987651, 987651, 987651, 987651, 'IN_PROGRESS', now(), 0)");
        s.execute("INSERT INTO job_workflow_event(id, job_id, event_type) VALUES (11, '" + job + "', 'ANSWER'), (12, '" + job + "', 'ANSWER'), (13, '" + job + "', 'ANSWER')");
        s.execute("INSERT INTO job_workflow_rule_answer(event_id, job_id, occurrence_id, rule_id, answer) VALUES (12, '" + job + "', 'section', 'rule', 'FAIL')");
        s.execute("INSERT INTO staged_workflow_evidence(evidence_id, organization_id, actor_id, job_id, context, content_type, sha256, expected_revision) VALUES ('00000000-0000-0000-0000-000000000002', 987651, 987651, '" + job + "', 'DEFECT', 'image/png', 'hash', 0)");
        s.execute("INSERT INTO workflow_evidence_association(evidence_id, job_id, event_id, context, occurrence_id, rule_id) VALUES ('00000000-0000-0000-0000-000000000002', '" + job + "', 12, 'DEFECT', 'section', 'rule')");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        var em = factory.createEntityManager();
        try {
          var requirements = new WorkflowEvidenceRequirementDao();
          requirements.em = em;
          var waivers = new WorkflowEvidenceWaiverDao();
          waivers.em = em;
          var associations = new WorkflowEvidenceAssociationDao();
          associations.em = em;
          em.getTransaction().begin();
          var j = em.getReference(Job.class, job);
          var intake = new WorkflowEvidenceRequirement(j, em.getReference(JobWorkflowEvent.class, 11L), EvidenceContext.INTAKE, null, null, null);
          var defect = new WorkflowEvidenceRequirement(j, em.getReference(JobWorkflowEvent.class, 12L), EvidenceContext.DEFECT, "section", "rule", null);
          var end = new WorkflowEvidenceRequirement(j, em.getReference(JobWorkflowEvent.class, 13L), EvidenceContext.FINAL, null, null, "SCRAPPED");
          requirements.persist(intake);
          requirements.persist(defect);
          requirements.persist(end);
          waivers.persist(new WorkflowEvidenceWaiver(intake, em.getReference(User.class, 987651L), "Impossible", OffsetDateTime.now()));
          em.getTransaction().commit();
          em.clear();
          assertEquals(3, requirements.findByJob(job).size());
          assertEquals("Impossible", waivers.findByRequirement(intake.getId()).getFirst().getReason());
          assertEquals(EvidenceContext.FINAL, requirements.find(end.getId()).getContext());
          assertTrue(waivers.existsForRequirement(intake.getId()));
          assertFalse(waivers.existsForRequirement(end.getId()));
          assertTrue(associations.satisfiesRequirement(defect.getId()));
          assertFalse(associations.satisfiesRequirement(intake.getId()));
          assertFalse(associations.satisfiesRequirement(end.getId()));
          assertEquals(java.util.List.of(end.getId()), requirements.findOutstandingByJob(job).stream()
              .map(WorkflowEvidenceRequirement::getId).toList());
          assertTrue(requirements.findOutstandingByJob(UUID.randomUUID()).isEmpty());
        } finally { em.close(); }
      }
      try (var c = source.getConnection(); var s = c.createStatement()) {
        assertThrows(Exception.class, () -> s.execute("UPDATE workflow_evidence_waiver SET reason = 'changed'"));
        assertThrows(Exception.class, () -> s.execute("DELETE FROM workflow_evidence_requirement"));
        assertThrows(Exception.class, () -> s.execute("INSERT INTO workflow_evidence_requirement(job_id, event_id, context) VALUES ('" + job + "', 12, 'DEFECT')"));
        assertThrows(Exception.class, () -> s.execute("INSERT INTO workflow_evidence_waiver(requirement_id, actor_id, reason) SELECT id, 987651, ' ' FROM workflow_evidence_requirement LIMIT 1"));
        assertThrows(Exception.class, () -> s.execute("INSERT INTO workflow_evidence_requirement(job_id, event_id, context) VALUES ('" + job + "', 11, 'INTAKE')"));
        assertThrows(Exception.class, () -> s.execute("INSERT INTO workflow_evidence_requirement(job_id, event_id, context, occurrence_id, rule_id) VALUES ('" + job + "', 12, 'DEFECT', 'wrong', 'rule')"));
        assertThrows(Exception.class, () -> s.execute("DELETE FROM workflow_evidence_waiver"));
      }
    }
  }
}