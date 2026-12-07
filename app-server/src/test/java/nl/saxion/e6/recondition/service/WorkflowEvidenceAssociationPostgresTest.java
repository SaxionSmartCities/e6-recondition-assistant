package nl.saxion.e6.recondition.service;

import jakarta.persistence.Persistence;
import jakarta.ws.rs.ForbiddenException;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.JobWorkflowRuleAnswerDao;
import nl.saxion.e6.recondition.repository.JobWorkflowStateDao;
import nl.saxion.e6.recondition.repository.UserDao;
import nl.saxion.e6.recondition.repository.WorkflowEvidenceAssociationDao;
import nl.saxion.e6.recondition.repository.WorkflowEvidenceCorrectionDao;
import nl.saxion.e6.recondition.security.KeycloakJwtUserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorkflowEvidenceAssociationPostgresTest {
    private static final UUID JOB = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void associationRollsBackAndCannotBeConsumedTwice() throws Exception {
        String url = System.getenv("TEST_POSTGRES_URL");
        assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
        try (var db = new PostgresTestDatabase(url)) {
            var source = db.source();
            Flyway.configure().dataSource(source).load().migrate();
            try (var c = source.getConnection(); var s = c.createStatement()) {
                seed(s);
                s.execute("UPDATE staged_workflow_evidence SET context = 'DEFECT' WHERE evidence_id = '10000000-0000-0000-0000-000000000004'");
            }
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
                var em = factory.createEntityManager();
                try {
                    var service = new WorkflowEvidenceAssociationService();
                    service.associations = injectEm(new WorkflowEvidenceAssociationDao(), em);
                    var actor = em.find(User.class, 987651L);
                    var photo = UUID.fromString("10000000-0000-0000-0000-000000000004");
                    var cursor = new WorkflowCursor("section", "rule");
                    em.getTransaction().begin();
                    service.associate(List.of(photo), actor, JOB, null, 12, EvidenceContext.DEFECT, cursor, null);
                    em.flush();
                    em.getTransaction().rollback();
                    em.clear();
                    em.getTransaction().begin();
                    actor = em.find(User.class, 987651L);
                    service.associate(List.of(photo), actor, JOB, null, 12, EvidenceContext.DEFECT, cursor, null);
                    em.getTransaction().commit();
                    em.clear();
                    em.getTransaction().begin();
                    var reloaded = em.find(User.class, 987651L);
                    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
                        () -> service.associate(List.of(photo), reloaded, JOB, null, 12, EvidenceContext.DEFECT, cursor, null));
                    em.getTransaction().rollback();
                } finally {
                    em.close();
                }
            }
        }
    }

    @Test
    void readsTypedMetadataAndEnforcesTenantAuthorization() throws Exception {
        String url = System.getenv("TEST_POSTGRES_URL");
        assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
        try (var db = new PostgresTestDatabase(url)) {
            var source = db.source();
            Flyway.configure().dataSource(source).load().migrate();
            try (var c = source.getConnection(); var s = c.createStatement()) {
                seed(s);
            }
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
                var em = factory.createEntityManager();
                try {
                    var service = new WorkflowEvidenceAssociationService();
                    service.states = injectEm(new JobWorkflowStateDao(), em);
                    service.associations = injectEm(new WorkflowEvidenceAssociationDao(), em);
                    service.answers = injectEm(new JobWorkflowRuleAnswerDao(), em);
                    service.corrections = injectEm(new WorkflowEvidenceCorrectionDao(), em);
                    var auth = new JobAuthorization();
                    auth.users = injectEm(new UserDao(), em);
                    set(auth, "jobs", injectEm(new JobDao(), em));
                    auth.identity = mock(SecurityIdentity.class);
                    auth.tokenMapper = mock(KeycloakJwtUserMapper.class);
                    var token = mock(JsonWebToken.class);
                    var user = em.find(User.class, 987651L);
                    var tokenUser = new User();
                    tokenUser.setIssuer("issuer");
                    tokenUser.setSubject("subject");
                    tokenUser.setOrganization(user.getOrganization());
                    tokenUser.setRoles(Set.of("operator"));
                    when(auth.identity.getToken()).thenReturn(token);
                    when(auth.identity.getRealUser()).thenReturn(user);
                    when(auth.tokenMapper.mapToUser(token)).thenReturn(tokenUser);
                    service.authorization = auth;

                    var results = service.list(JOB);
                    assertEquals(3, results.size());
                    assertEquals(List.of(EvidenceContext.INTAKE, EvidenceContext.DEFECT, EvidenceContext.FINAL), results.stream().map(WorkflowEvidenceAssociationService.Metadata::context).toList());
                    for (int i = 0; i < results.size(); i++) {
                        var item = results.get(i);
                        assertEquals(UUID.fromString(String.format("10000000-0000-0000-0000-%012d", i + 1)), item.evidenceId());
                        assertEquals(JOB, item.jobId());
                        assertEquals(i + 11L, item.eventId());
                        assertEquals("ab/cd/file" + (i + 1) + ".png", item.filePath());
                        assertEquals("image/png", item.contentType());
                        assertEquals("digest" + (i + 1), item.sha256());
                        assertEquals(100 + i, item.size());
                        assertEquals("issuer", item.actorIssuer());
                        assertEquals("subject", item.actorSubject());
                        assertEquals(OffsetDateTime.parse("2025-01-01T00:00:00Z"), item.recordedAt());
                    }
                    assertNull(results.get(0).occurrenceId());
                    assertNull(results.get(0).answer());
                    assertNull(results.get(0).disposition());
                    assertEquals("section", results.get(1).occurrenceId());
                    assertEquals("rule", results.get(1).ruleId());
                    assertEquals("FAIL", results.get(1).answer());
                    assertNull(results.get(1).disposition());
                    assertNull(results.get(2).answer());
                    assertNull(results.get(2).ruleId());
                    assertEquals("COMPLETED", results.get(2).disposition());
                    assertThrows(ForbiddenException.class, () -> service.list(OTHER));
                    var admin = em.find(User.class, 987653L);
                    var adminToken = new User();
                    adminToken.setIssuer("issuer");
                    adminToken.setSubject("admin");
                    adminToken.setOrganization(admin.getOrganization());
                    adminToken.setRoles(Set.of("administrator"));
                    when(auth.identity.getRealUser()).thenReturn(admin);
                    when(auth.tokenMapper.mapToUser(token)).thenReturn(adminToken);
                    assertEquals(1, service.list(OTHER).size());
                    assertEquals(OTHER, service.list(OTHER).getFirst().jobId());
                } finally {
                    em.close();
                }
            }
        }
    }

    private static <T> T injectEm(T dao, Object em) throws Exception {
        set(dao, "em", em);
        return dao;
    }

    private static void set(Object target, String name, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static void seed(Statement s) throws Exception {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (987651, 'one', 'One', 'one.test', 'one', 'ACTIVE', 0), (987652, 'two', 'Two', 'two.test', 'two', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, email, issuer, subject, status, organization_id) VALUES (987651, 'a@one.test', 'issuer', 'subject', 'ACTIVE', 987651), (987652, 'b@two.test', 'issuer', 'other', 'ACTIVE', 987652), (987653, 'admin@one.test', 'issuer', 'admin', 'ACTIVE', 987651)");
        s.execute("INSERT INTO user_role(user_id, role_name) VALUES (987651, 'operator'), (987653, 'administrator')");
        s.execute("INSERT INTO device_family(id) VALUES (987651)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (987651, 987651)");
        s.execute("INSERT INTO device(id, organization_id, identifier, device_type_id) VALUES (987651, 987651, 'one', 987651), (987652, 987652, 'two', 987651)");
        s.execute("INSERT INTO configuration_payload(id, payload, schema_version, checksum, record_version, created_at, created_by) VALUES (987651, '{\"formatVersion\":3,\"sourceConfigurations\":[{\"id\":1,\"versionNumber\":1,\"status\":\"PUBLISHED\",\"configurationSet\":{\"id\":1,\"displayName\":\"Test\",\"scopeType\":\"ORGANIZATION\"}}],\"sections\":[]}', 'workflow-snapshot/3', 'evidence', 0, now(), 987651)");
        s.execute("INSERT INTO job(id, organization_id, device_id, operator_id, configuration_payload_id, status, created_at, action_revision) VALUES ('" + JOB + "', 987651, 987651, 987651, 987651, 'COMPLETED', now(), 0), ('" + OTHER + "', 987652, 987652, 987652, 987651, 'IN_PROGRESS', now(), 0)");
        s.execute("INSERT INTO job_workflow_state(job_id, snapshot, lifecycle) VALUES ('" + JOB + "', '{}', 'COMPLETED'), ('" + OTHER + "', '{}', 'IN_PROGRESS')");
        for (int i = 1; i <= 5; i++) {
            boolean other = i == 5;
            String job = other ? OTHER.toString() : JOB.toString();
            long org = other ? 987652 : 987651;
            String id = String.format("10000000-0000-0000-0000-%012d", i);
            String context = i == 2 ? "DEFECT" : i == 3 ? "FINAL" : "INTAKE";
            s.execute("INSERT INTO file_descriptor(id, owned_by, index_key, filename, file_size, system_file, temp_file, created_at, created_by) VALUES (" + i + ", " + org + ", 'abcd', 'file" + i + ".png', " + (99 + i) + ", false, false, now(), " + org + ")");
            s.execute("INSERT INTO staged_workflow_evidence(evidence_id, organization_id, actor_id, job_id, context, content_type, sha256, file_id, expected_revision) VALUES ('" + id + "', " + org + ", " + org + ", '" + job + "', '" + context + "', 'image/png', 'digest" + i + "', " + i + ", 0)");
          if (i == 4) {
            continue;
          }
            s.execute("INSERT INTO job_workflow_event(id, job_id, event_type, recorded_at) VALUES (" + (10 + i) + ", '" + job + "', 'ANSWER', '2025-01-01T00:00:00Z')");
          if (i == 2) {
            s.execute("INSERT INTO job_workflow_rule_answer(event_id, job_id, occurrence_id, rule_id, answer) VALUES (12, '" + JOB + "', 'other', 'rule', 'PASS'), (12, '" + JOB + "', 'section', 'rule', 'FAIL')");
          }
            String details = i == 2 ? "'section', 'rule', NULL" : i == 3 ? "NULL, NULL, 'COMPLETED'" : "NULL, NULL, NULL";
            s.execute("INSERT INTO workflow_evidence_association(evidence_id, job_id, event_id, context, occurrence_id, rule_id, disposition) VALUES ('" + id + "', '" + job + "', " + (10 + i) + ", '" + context + "', " + details + ")");
        }
    }
}
