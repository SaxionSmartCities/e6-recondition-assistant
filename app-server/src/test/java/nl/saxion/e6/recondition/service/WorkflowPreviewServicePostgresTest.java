package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.security.PreviewTokenCodec;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.preview.WorkflowPreviewService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorkflowPreviewServicePostgresTest {
    private PostgresTestDatabase database;
    private PGSimpleDataSource source;
    private EntityManagerFactory factory;
    private EntityManager em;
    private WorkflowPreviewService service;
    private SecurityIdentity identity;
    private User user;

    @BeforeEach
    void setup() throws Exception {
        String url = System.getenv("TEST_POSTGRES_URL");
        assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
        database = new PostgresTestDatabase(url);
        source = database.source();
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
        database.clearSeedData();
        sql("INSERT INTO device_family(id) VALUES (1)");
        sql("INSERT INTO device_type(id, device_family) VALUES (1, 1)");
        sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'one', 'One', 'one.test', 'one', 'ACTIVE', 0), (2, 'two', 'Two', 'two.test', 'two', 'ACTIVE', 0)");
        sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE'), (2, 2, 'c@d', 'i', 't', 'ACTIVE')");
        sql("INSERT INTO configuration_set(id, device_type_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (1, 1, 'ORGANIZATION', 1, 'test', now(), 1)");
        sql("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, type_uses_family, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, '1.0.0', false, false, false, now(), 1), (2, 1, 2, 'DRAFT', 0, '1.0.0', false, false, false, now(), 1)");
        sql("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1)");
        sql("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (1, 'Old', 'old', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 1, true), (2, 'New', 'new', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 1, true)");
        sql("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (1, 1, 'check', 'REPLACE', 1, 0, now(), 1), (2, 2, 'check', 'REPLACE', 1, 0, now(), 1)");
        sql("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (1, 1, 1), (2, 2, 1)");
        sql("INSERT INTO device(id, organization_id, identifier, device_type_id) VALUES (1, 1, 'existing-device', 1)");
        sql("INSERT INTO configuration_payload(id, payload, schema_version, checksum, record_version, created_at, created_by) VALUES (987651, '{}', '1', 'existing-payload', 0, now(), 1)");
        sql("INSERT INTO job(id, organization_id, device_id, operator_id, configuration_payload_id, status, cursor, action_revision, created_at) VALUES (1, 1, 1, 1, 987651, 'IN_PROGRESS', 'legacy', 3, now())");
        factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
        em = factory.createEntityManager();
        user = em.find(User.class, 1L);
        user.getOrganization().getId();
        em.detach(user);
        user.setRoles(Set.of("SUPERVISOR"));
        identity = mock(SecurityIdentity.class);
        when(identity.getRealUser()).thenReturn(user);
        var authorization = inject(new ConfigurationAuthorization(), "identity", identity);
        var payloads = inject(inject(new ConfigurationPayloadDao(), "em", em), "identity", identity);
        var resolver = new WorkflowSnapshotResolver();
        resolver.versions = inject(new ConfigurationVersionDao(), "em", em);
        resolver.payloads = payloads;
        resolver.objectMapper = new ObjectMapper();
        resolver.authorization = authorization;
        service = new WorkflowPreviewService();
        inject(service, "identity", identity);
        inject(service, "deviceTypes", inject(new DeviceTypeDao(), "em", em));
        inject(service, "payloads", payloads);
        inject(service, "resolver", resolver);
        inject(service, "tokens", new PreviewTokenCodec(Optional.of(Base64.getEncoder().encodeToString(new byte[32]))));
        inject(service, "mapper", new ObjectMapper());
    }

    @AfterEach
    void teardown() throws Exception {
        if (em != null) {
          if (em.getTransaction().isActive()) {
            em.getTransaction().rollback();
          }
            em.close();
        }
      if (factory != null) {
        factory.close();
      }
      if (database != null) {
        database.close();
      }
    }

    @Test
    void pinsDraftAndReplaysAfterEditAndPublicationWithoutOperationalWrites() throws Exception {
        var before = operationalContents();
        em.getTransaction().begin();
        var created = service.create(1L);
        assertEquals(2L, created.snapshot().sourceConfigurations().getLast().id());
        assertEquals("new", created.snapshot().sections().getFirst().rules().getFirst().ruleId());
        var event = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.ANSWER,
                created.state().cursor(), WorkflowExecution.Outcome.PASS, null, null, null);
        var request = new WorkflowPreviewService.Request(created.token(), List.of(event));
        var expected = service.execute(request);
        em.getTransaction().commit();
        assertEquals(2, count("configuration_payload"));
        sql("UPDATE config_section_rule SET rule_id = 1 WHERE configuration_section_id = 2");
        sql("UPDATE configuration_version SET status = 'RETIRED' WHERE id = 1");
        sql("UPDATE configuration_version SET status = 'PUBLISHED' WHERE id = 2");
        em.clear();
        em.getTransaction().begin();
        assertEquals(expected, service.execute(request));
        var latest = service.create(1L);
        assertEquals("old", latest.snapshot().sections().getFirst().rules().getFirst().ruleId());
        assertEquals(expected, service.execute(request));
        em.getTransaction().commit();
        assertEquals(3, count("configuration_payload"));
        assertEquals(before, operationalContents());
    }

    @Test
    void simulatesFullRepairAndEvidenceLifecycleWithoutOperationalWrites() throws Exception {
        var before = operationalContents();
        em.getTransaction().begin();
        var created = service.create(1L);
        var cursor = created.state().cursor();

        var failEvent = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.ANSWER,
                cursor, WorkflowExecution.Outcome.FAIL, null, null, null);
        var escalated = service.execute(new WorkflowPreviewService.Request(created.token(), List.of(failEvent)));
        assertEquals(WorkflowExecution.Status.ESCALATED, escalated.status());

        var reviewRepair = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.REVIEW,
                cursor, null, null, WorkflowExecution.Decision.REPAIR, "Send to repair bench");
        var inRepair = service.execute(new WorkflowPreviewService.Request(created.token(), List.of(failEvent, reviewRepair)));
        assertEquals(WorkflowExecution.Status.IN_REPAIR, inRepair.status());

        var repairDone = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.REPAIR_DECISION,
                cursor, null, null, null, WorkflowExecution.RepairDecision.REPAIR_DONE, null, "Fixed hardware fault");
        var repaired = service.execute(new WorkflowPreviewService.Request(created.token(), List.of(failEvent, reviewRepair, repairDone)));
        assertEquals(WorkflowExecution.Status.REPAIRED, repaired.status());

        var resume = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.COMMAND,
                repaired.cursor(), null, WorkflowExecution.Command.RESUME, null, null);
        var restarted = service.execute(new WorkflowPreviewService.Request(created.token(), List.of(failEvent, reviewRepair, repairDone, resume)));
        assertEquals(WorkflowExecution.Status.IN_PROGRESS, restarted.status());

        var passEvent = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.ANSWER,
                restarted.cursor(), WorkflowExecution.Outcome.PASS, null, null, null);
        var completed = service.execute(new WorkflowPreviewService.Request(created.token(), List.of(failEvent, reviewRepair, repairDone, resume, passEvent)));
        assertEquals(WorkflowExecution.Status.COMPLETED, completed.status());

        em.getTransaction().commit();
        assertEquals(before, operationalContents());
    }

    @Test
    void rollsBackSnapshotWhenSigningKeyUnavailable() throws Exception {
        inject(service, "tokens", new PreviewTokenCodec(Optional.empty()));
        long before = count("configuration_payload");
        em.getTransaction().begin();
        assertThrows(IllegalStateException.class, () -> service.create(1L));
        em.getTransaction().rollback();
        assertEquals(before, count("configuration_payload"));
        inject(service, "tokens", new PreviewTokenCodec(Optional.of(Base64.getEncoder().encodeToString(new byte[32]))));
        em.clear();
        em.getTransaction().begin();
        var retried = service.create(1L);
        em.getTransaction().commit();
        assertEquals(2L, retried.snapshot().sourceConfigurations().getLast().id());
        assertEquals(before + 1, count("configuration_payload"));
    }

    @Test
    void rejectsInvalidTokenStaleHistoryAndOtherOrganization() throws Exception {
        em.getTransaction().begin();
        var created = service.create(1L);
        em.getTransaction().commit();
        em.clear();
        em.getTransaction().begin();
        assertThrows(BadRequestException.class, () -> service.execute(new WorkflowPreviewService.Request("bad", List.of())));
        var bad = new WorkflowPreviewService.Event(WorkflowPreviewService.EventType.ANSWER,
                new nl.saxion.e6.recondition.domain.workflow.WorkflowCursor("stale", "stale"), WorkflowExecution.Outcome.PASS, null, null, null);
        assertThrows(BadRequestException.class, () -> service.execute(new WorkflowPreviewService.Request(created.token(), List.of(bad))));
        var other = em.find(User.class, 2L);
        other.getOrganization().getId();
        em.detach(other);
        other.setRoles(Set.of("SUPERVISOR"));
        when(identity.getRealUser()).thenReturn(other);
        assertThrows(ForbiddenException.class, () -> service.execute(new WorkflowPreviewService.Request(created.token(), List.of())));
        other.setRoles(Set.of("TECHNICIAN"));
        assertThrows(ForbiddenException.class, () -> service.create(1L));
        em.getTransaction().rollback();
        assertEquals(2, count("configuration_payload"));
    }

    @Test
    void selectionHoldsGateUntilCommitAndReplaySurvivesPublication() throws Exception {
        var before = operationalContents();
        em.getTransaction().begin();
        var created = service.create(1L);
        int blocker = ((Number) em.createNativeQuery("select pg_backend_pid()").getSingleResult()).intValue();
        var pid = new CompletableFuture<Integer>();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var publication = executor.submit(() -> {
                try (var connection = source.getConnection(); var statement = connection.createStatement()) {
                    connection.setAutoCommit(false);
                    try (var result = statement.executeQuery("select pg_backend_pid()")) {
                        result.next();
                        pid.complete(result.getInt(1));
                    }
                    statement.executeQuery("select id from configuration_publication_gate where id = 1 for update").close();
                    statement.executeUpdate("UPDATE configuration_version SET status = 'RETIRED' WHERE id = 1");
                    statement.executeUpdate("UPDATE configuration_version SET status = 'PUBLISHED' WHERE id = 2");
                    connection.commit();
                } catch (Exception e) {
                    pid.completeExceptionally(e);
                    throw e;
                }
                return null;
            });
            try {
                assertBlockedBy(pid.get(10, TimeUnit.SECONDS), blocker);
                assertFalse(publication.isDone());
            } finally {
                em.getTransaction().commit();
            }
            publication.get(10, TimeUnit.SECONDS);
        }
        em.clear();
        em.getTransaction().begin();
        assertEquals(created.state(), service.execute(new WorkflowPreviewService.Request(created.token(), List.of())));
        assertEquals(2L, service.create(1L).snapshot().sourceConfigurations().getLast().id());
        em.getTransaction().commit();
        assertEquals(before, operationalContents());
    }

    private void assertBlockedBy(int waiting, int blocker) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            try (var connection = source.getConnection();
                 var statement = connection.prepareStatement("select ? = any(pg_blocking_pids(?))")) {
                statement.setInt(1, blocker);
                statement.setInt(2, waiting);
                try (var result = statement.executeQuery()) {
                    result.next();
                    if (result.getBoolean(1)) return;
                }
            }
            Thread.sleep(25);
        }
        throw new AssertionError("publisher was not blocked by preview transaction");
    }

    private Map<String, String> operationalContents() throws Exception {
        var counts = new java.util.TreeMap<String, String>();
        try (var connection = source.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("select table_name from information_schema.tables where table_schema = 'public' and table_type = 'BASE TABLE' and table_name not in ('configuration_payload', 'configuration_version', 'config_section_rule')")) {
          while (rows.next()) {
            String table = rows.getString(1);
            try (var query = connection.createStatement(); var data = query.executeQuery(
                    "select coalesce(string_agg(row_to_json(t)::text, E'\\n' order by row_to_json(t)::text), '') from \"" + table.replace("\"", "\"\"") + "\" t")) {
                data.next();
                counts.put(table, data.getString(1));
            }
          }
        }
        assertFalse(counts.isEmpty());
        return counts;
    }

    private long count(String table) throws Exception {
        try (var connection = source.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("select count(*) from " + table)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private void sql(String query) throws Exception {
        try (var connection = source.getConnection(); var statement = connection.createStatement()) {
            statement.execute(query);
        }
    }

    private static <T> T inject(T target, String name, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
        return target;
    }
}
