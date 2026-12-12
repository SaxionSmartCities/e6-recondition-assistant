package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import jakarta.persistence.Persistence;
import java.time.OffsetDateTime;
import java.util.Map;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class WorkflowDashboardPostgresTest {
  @Test
  void scopedViewsAndCountsExcludeLegacyJobsAndOrderTies() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var db = new PostgresTestDatabase(url)) {
      var source = db.source();
      Flyway.configure().dataSource(source).load().migrate();
      try (var c = source.getConnection(); var s = c.createStatement()) {
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (987651, 'one', 'One', 'one.test', 'one', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, email, issuer, subject, status, organization_id, display_name) VALUES (987651, 'a@one.test', 'i', 's', 'ACTIVE', 987651, 'Alex Operator')");
        s.execute("INSERT INTO device_family(id) VALUES (987651)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (987651, 987651)");
        s.execute("INSERT INTO device(id, organization_id, identifier, device_type_id) VALUES (987651, 987651, 'serial', 987651)");
        s.execute("INSERT INTO configuration_payload(id, payload, schema_version, checksum, record_version, created_at, created_by) VALUES (987651, '{\"formatVersion\":3,\"sourceConfigurations\":[{\"id\":1,\"versionNumber\":1,\"status\":\"PUBLISHED\",\"configurationSet\":{\"id\":1,\"displayName\":\"Test\",\"scopeType\":\"ORGANIZATION\"}}],\"sections\":[]}', 'workflow-snapshot/3', 'dashboard', 0, now(), 987651), (987652, '{}', '1', 'legacy', 0, now(), 987651)");
        String[] statuses = {"IN_PROGRESS", "ESCALATED", "PENDING_EVIDENCE", "COMPLETED", "SCRAPPED", "TERMINATED", "FAILED"};
        for (int i = 0; i < statuses.length; i++) {
          long id = i + 1L;
          s.execute("INSERT INTO job(id, organization_id, device_id, operator_id, configuration_payload_id, status, created_at, action_revision) VALUES ('" + id + "', 987651, 987651, 987651, 987651, '" + statuses[i] + "', '2025-01-01', 0)");
        }
        s.execute("INSERT INTO job_workflow_event(job_id, event_type, cursor_occurrence_id, cursor_rule_id, recorded_at) VALUES (2, 'START', null, null, '2025-01-01T11:00:00Z'), (2, 'TECH_REVIEW', 'safety-1', 'gate', '2025-01-01T12:00:00Z'), (2, 'EVIDENCE_PROGRESS', null, null, '2025-01-02T10:00:00Z')");
        s.execute("INSERT INTO job(id, organization_id, device_id, operator_id, configuration_payload_id, status, created_at, action_revision) VALUES (99, 987651, 987651, 987651, 987652, 'IN_PROGRESS', '2025-01-01', 0)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        var em = factory.createEntityManager();
        try {
          var dao = new JobDao();
          var field = JobDao.class.getDeclaredField("em"); field.setAccessible(true); field.set(dao, em);
          assertEquals(3, dao.dashboardCount(987651L, 987651L, "active"));
          assertEquals(1, dao.dashboardCount(987651L, null, "escalated"));
          assertEquals(4, dao.dashboardCount(null, null, "completed"));
          assertEquals(0, dao.dashboardCount(987651L, 123L, "active"));
          var page = dao.dashboardQueue(987651L, null, "active", 1, 1);
          var row = page.getFirst();
          assertEquals(2L, row.job().getId());
          assertEquals("serial", row.device().getIdentifier());
          assertEquals(987651L, row.deviceFamilyId());
          assertEquals("Alex Operator", row.operatorDisplayName());
          assertEquals(OffsetDateTime.parse("2025-01-02T10:00:00Z").toInstant(), row.lastEventAt().toInstant());
          assertNull(dao.dashboardQueue(987651L, null, "active", 0, 1).getFirst().lastEventAt());
          var events = new JobWorkflowEventDao();
          var eventField = JobWorkflowEventDao.class.getDeclaredField("em"); eventField.setAccessible(true); eventField.set(events, em);
          assertEquals(OffsetDateTime.parse("2025-01-01T12:00:00Z").toInstant(), events.lastTransitionAt(2L).orElseThrow().toInstant());
          assertTrue(events.lastTransitionAt(1L).isEmpty());
        } finally { em.close(); }
      }
    }
  }
}