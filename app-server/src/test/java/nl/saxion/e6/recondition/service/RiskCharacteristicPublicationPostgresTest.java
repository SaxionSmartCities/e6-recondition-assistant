package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Persistence;
import jakarta.ws.rs.WebApplicationException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.RiskCharacteristicDao;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class RiskCharacteristicPublicationPostgresTest {
    @Test
    void historyAndDraftReferences() throws Exception {
        try (var db = database()) {
            var source = db.source();
            fixture(source);
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
                var em = factory.createEntityManager();
                try {
                    var service = service(em);
                    em.getTransaction().begin();
                    service.update(101L, "DRAFT_RISK", "Draft changed", null, null);
                    for (long id : new long[]{102, 103}) {
                        assertEquals(409, assertThrows(WebApplicationException.class,
                                () -> service.update(id, id == 102 ? "PUBLISHED_RISK" : "RETIRED_RISK", "Changed", null, null)).getResponse().getStatus());
                        assertEquals(409, assertThrows(WebApplicationException.class, () -> service.delete(id)).getResponse().getStatus());
                    }
                    service.delete(104L);
                    em.getTransaction().commit();
                } finally {
                    if (em.getTransaction().isActive()) em.getTransaction().rollback();
                    em.close();
                }
            }
        }
    }

    @Test
    void riskUpdateCommitsBeforeWaitingPublicationWithUnchangedReview() throws Exception {
        try (var db = database()) {
            var source = db.source();
            fixture(source);
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
                 var executor = Executors.newSingleThreadExecutor()) {
                var updater = factory.createEntityManager();
                try {
                    var review = committedReview(factory, 1L);
                    updater.getTransaction().begin();
                    assertEquals("Updated before publication", service(updater)
                            .update(101L, "DRAFT_RISK", "Updated before publication", null, null).characteristic());
                    int blocker = pid(updater);
                    var waitingPid = new CompletableFuture<Integer>();
                    var waiting = executor.submit(() -> {
                        var em = factory.createEntityManager();
                        try {
                            em.getTransaction().begin();
                            waitingPid.complete(pid(em));
                            var publisher = publisher(em);
                            assertGlobalImpact(publisher, 1L);
                            assertEquals(review.fingerprint(), publisher.impact().calculate(1L).fingerprint());
                            publisher.service().publish(1L, 1L, review.candidateRevision(), review.fingerprint(), true);
                            String observed = (String) em.createNativeQuery("select characteristic from risk_characteristic where id = 101").getSingleResult();
                            em.getTransaction().commit();
                            return observed;
                        } finally {
                            if (em.getTransaction().isActive()) em.getTransaction().rollback();
                            em.close();
                        }
                    });
                    try {
                        assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker);
                    } finally {
                        updater.getTransaction().commit();
                    }
                    assertEquals("Updated before publication", waiting.get(10, TimeUnit.SECONDS));
                    try (var c = source.getConnection(); var s = c.createStatement();
                         var rows = s.executeQuery("select v.status, r.characteristic from configuration_version v join configuration_section s on s.configuration_version_id = v.id join config_section_rule l on l.configuration_section_id = s.id join rule ru on ru.id = l.rule_id join risk_characteristic r on r.id = ru.risk_characteristic_id where v.id = 1")) {
                        assertTrue(rows.next());
                        assertEquals("PUBLISHED", rows.getString(1));
                        assertEquals("Updated before publication", rows.getString(2));
                        assertFalse(rows.next());
                    }
                    updater.getTransaction().begin();
                    assertEquals(409, assertThrows(WebApplicationException.class,
                            () -> service(updater).update(101L, "DRAFT_RISK", "Still editable", null, null)).getResponse().getStatus());
                    updater.getTransaction().rollback();
                    assertPersistedState(source, "PUBLISHED", "RETIRED", "Updated before publication");
                } finally {
                    if (updater.getTransaction().isActive()) updater.getTransaction().rollback();
                    updater.close();
                }
            }
        }
    }

    @Test
    void publicationCommitsBeforeWaitingRiskUpdate() throws Exception {
        try (var db = database()) {
            var source = db.source();
            fixture(source);
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
                 var executor = Executors.newSingleThreadExecutor()) {
                var publisher = factory.createEntityManager();
                try {
                    var report = committedReview(factory, 1L);
                    publisher.getTransaction().begin();
                    var publishing = publisher(publisher);
                    publishing.service().publish(1L, 1L, report.candidateRevision(), report.fingerprint(), true);
                    int blocker = pid(publisher);
                    var waitingPid = new CompletableFuture<Integer>();
                    var waiting = executor.submit(() -> {
                        var em = factory.createEntityManager();
                        try {
                            em.getTransaction().begin();
                            waitingPid.complete(pid(em));
                            var service = service(em);
                            int status = assertThrows(WebApplicationException.class,
                                    () -> service.update(101L, "DRAFT_RISK", "Too late", null, null)).getResponse().getStatus();
                            em.getTransaction().rollback();
                            return status;
                        } finally {
                            if (em.getTransaction().isActive()) em.getTransaction().rollback();
                            em.close();
                        }
                    });
                    try {
                        assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker);
                    } finally {
                        publisher.getTransaction().commit();
                    }
                    assertEquals(409, waiting.get(10, TimeUnit.SECONDS));
                    assertPersistedState(source, "PUBLISHED", "RETIRED", "Draft");
                } finally {
                    if (publisher.getTransaction().isActive()) publisher.getTransaction().rollback();
                    publisher.close();
                }
            }
        }
    }

    @Test
    void localReviewBecomesStaleWhenImpactChangesAfterRiskEdit() throws Exception {
        try (var db = database()) {
            var source = db.source();
            fixture(source);
            try (var c = source.getConnection(); var s = c.createStatement()) {
                s.execute("UPDATE configuration_set SET scope_type = 'ORGANIZATION', organization_id = 1 WHERE id = 1");
                s.execute("UPDATE configuration_version SET type_uses_family = false, intake_photo_required = false, final_photo_required = false WHERE id IN (1, 2)");
                s.execute("UPDATE configuration_section SET override_mode = 'REPLACE', sort_order = 1 WHERE id IN (1, 2)");
                s.execute("UPDATE config_section_rule SET sort_order = 1 WHERE configuration_section_id IN (1, 2)");
                s.execute("UPDATE rule SET photo_required = 'NO', hazardous_answer = 'YES' WHERE id IN (1, 2)");
            }
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
                var review = committedReview(factory, 1L);
                var em = factory.createEntityManager();
                try {
                    em.getTransaction().begin();
                    var candidate = em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, 1L);
                    new nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration(resolver().resolveSelection(
                            new WorkflowSnapshotResolver.Selection(java.util.List.of(), java.util.List.of(candidate)))).start();
                    em.getTransaction().commit();
                    em.clear();
                    assertEquals(java.util.List.of(new PublicationImpactService.Availability(1L, 1L, true)), review.availability());
                    em.getTransaction().begin();
                    service(em).update(101L, "DRAFT_RISK", "Changed risk", null, null);
                    em.getTransaction().commit();
                    em.clear();
                    assertEquals(review.fingerprint(), committedReview(factory, 1L).fingerprint());
                    em.getTransaction().begin();
                    var p = publisher(em);
                    p.service().updateVersionSettings(1L, review.candidateRevision(), null, true);
                    em.getTransaction().commit();
                    em.clear();
                    em.getTransaction().begin();
                    var changed = p.impact().calculate(1L);
                    assertEquals(java.util.List.of(new PublicationImpactService.Availability(1L, 1L, false)), changed.availability());
                    assertNotEquals(review.fingerprint(), changed.fingerprint());
                    var error = assertThrows(PublicationConflictException.class, () -> p.service().publish(1L, 1L, review.candidateRevision(), review.fingerprint(), true));
                    assertEquals(PublicationConflictException.Code.STALE_REPORT, error.code());
                    em.getTransaction().rollback();
                    assertPersistedState(source, "DRAFT", "PUBLISHED", "Changed risk");
                } finally {
                    if (em.getTransaction().isActive()) em.getTransaction().rollback();
                    em.close();
                }
            }
        }
    }

    @Test
    void competingImpactRequestsSerializeAndPublicationFailsClosed() throws Exception {
        try (var db = database()) {
            var source = db.source();
            fixture(source);
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
                 var executor = Executors.newSingleThreadExecutor()) {
                var first = factory.createEntityManager();
                var second = factory.createEntityManager();
                try {
                    first.getTransaction().begin();
                    var firstPublisher = publisher(first);
                    var secondPublisher = publisher(second);
                    assertGlobalImpact(firstPublisher, 1L);
                    first.getTransaction().commit();
                    first.clear();
                    second.getTransaction().begin();
                    assertGlobalImpact(secondPublisher, 1L);
                    second.getTransaction().commit();
                    second.clear();
                    first.getTransaction().begin();
                    second.getTransaction().begin();
                    assertGlobalImpact(firstPublisher, 1L);
                    assertStalePublicationRejected(firstPublisher, 1L, 1L, 0);
                    int blocker = pid(first);
                    int waitingPid = pid(second);
                    var waiting = executor.submit(() -> {
                        assertGlobalImpact(secondPublisher, 1L);
                        assertStalePublicationRejected(secondPublisher, 1L, 1L, 0);
                    });
                    try {
                        assertBlockedBy(source, waitingPid, blocker);
                    } finally {
                        first.getTransaction().commit();
                    }
                    waiting.get(10, TimeUnit.SECONDS);
                    second.getTransaction().rollback();
                    try (var c = source.getConnection(); var s = c.createStatement();
                         var rows = s.executeQuery("select id, status from configuration_version where id in (1, 2) order by id")) {
                        assertTrue(rows.next());
                        assertEquals("DRAFT", rows.getString(2));
                        assertTrue(rows.next());
                        assertEquals("PUBLISHED", rows.getString(2));
                    }
                } finally {
                    if (first.getTransaction().isActive()) first.getTransaction().rollback();
                    if (second.getTransaction().isActive()) second.getTransaction().rollback();
                    first.close();
                    second.close();
                }
            }
        }
    }

    @Test
    void unavailablePublicationLeavesCandidateAndPublishedVersionUnchanged() throws Exception {
        try (var db = database()) {
            var source = db.source();
            fixture(source);
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
                var em = factory.createEntityManager();
                try {
                    em.getTransaction().begin();
                    var publisher = publisher(em);
                    assertGlobalImpact(publisher, 1L);
                    assertStalePublicationRejected(publisher, 1L, 1L, 0);
                    em.getTransaction().commit();
                    try (var c = source.getConnection(); var s = c.createStatement();
                         var rows = s.executeQuery("select status from configuration_version where id in (1, 2) order by id")) {
                        assertTrue(rows.next());
                        assertEquals("DRAFT", rows.getString(1));
                        assertTrue(rows.next());
                        assertEquals("PUBLISHED", rows.getString(1));
                    }
                } finally {
                    if (em.getTransaction().isActive()) em.getTransaction().rollback();
                    em.close();
                }
            }
        }
    }

    @Test
    void nestedSectionEditIncrementsRevisionWhilePublicationUnavailable() throws Exception {
        try (var db = database()) {
            var source = db.source();
            fixture(source);
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
                var em = factory.createEntityManager();
                try {
                    var publisher = publisher(em);
                    em.getTransaction().begin();
                    int revision = em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, 1L).getVersion();
                    var review = publisher.impact().calculate(1L);
                    em.getTransaction().commit();
                    em.clear();
                    em.getTransaction().begin();
                    publisher.service().updateSection(1L, 1L, new nl.saxion.e6.recondition.service.dto.SectionWriteRequest(
                            "check", nl.saxion.e6.recondition.domain.OverrideModeType.MERGE, true, 0, java.util.List.of(1L), 0));
                    em.getTransaction().commit();
                    em.clear();
                    em.getTransaction().begin();
                    assertTrue(em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, 1L).getVersion() > revision);
                    assertGlobalImpact(publisher, 1L);
                    assertNotEquals(review.fingerprint(), publisher.impact().calculate(1L).fingerprint());
                    var error = assertThrows(PublicationConflictException.class, () -> publisher.service().publish(1L, 1L, revision, review.fingerprint(), true));
                    assertEquals(PublicationConflictException.Code.STALE_REPORT, error.code());
                    em.getTransaction().rollback();
                    assertPersistedState(source, "DRAFT", "PUBLISHED", "Draft");
                } finally {
                    if (em.getTransaction().isActive()) em.getTransaction().rollback();
                    em.close();
                }
            }
        }
    }

    @Test
    void distinctFamilyImpactRequestsSerializeAndFailClosed() throws Exception {
        try (var db = database()) {
            var source = db.source();
            fixture(source);
            familyCandidates(source, false);
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
                 var executor = Executors.newSingleThreadExecutor()) {
                var first = factory.createEntityManager();
                var second = factory.createEntityManager();
                try {
                    var a = publisher(first);
                    var b = publisher(second);
                    first.getTransaction().begin();
                    assertGlobalImpact(a, 1L);
                    first.getTransaction().commit();
                    first.clear();
                    second.getTransaction().begin();
                    assertGlobalImpact(b, 4L);
                    second.getTransaction().commit();
                    second.clear();
                    first.getTransaction().begin();
                    assertGlobalImpact(a, 1L);
                    assertStalePublicationRejected(a, 1L, 1L, 0);
                    second.getTransaction().begin();
                    int blocker = pid(first);
                    int waiter = pid(second);
                    var waiting = executor.submit(() -> {
                        assertGlobalImpact(b, 4L);
                        assertStalePublicationRejected(b, 4L, 4L, 0);
                    });
                    try {
                        assertBlockedBy(source, waiter, blocker);
                    } finally {
                        first.getTransaction().commit();
                    }
                    waiting.get(10, TimeUnit.SECONDS);
                    second.getTransaction().rollback();
                    try (var c = source.getConnection(); var s = c.createStatement();
                         var rows = s.executeQuery("select status from configuration_version where id in (1, 4) order by id")) {
                        assertTrue(rows.next()); assertEquals("DRAFT", rows.getString(1));
                        assertTrue(rows.next()); assertEquals("DRAFT", rows.getString(1));
                    }
                } finally {
                    if (first.getTransaction().isActive()) first.getTransaction().rollback();
                    if (second.getTransaction().isActive()) second.getTransaction().rollback();
                    first.close(); second.close();
                }
            }
        }
    }

    @Test
    void removalFirstTransferCannotProceedWhilePublicationUnavailable() throws Exception {
        try (var db = database()) {
            var source = db.source();
            fixture(source);
            familyCandidates(source, true);
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
                var em = factory.createEntityManager();
                try {
                    var p = publisher(em);
                    em.getTransaction().begin();
                    assertGlobalImpact(p, 4L);
                    assertGlobalImpact(p, 1L);
                    assertStalePublicationRejected(p, 1L, 1L, 0);
                    em.getTransaction().commit();
                    em.clear();
                    em.getTransaction().begin();
                    assertGlobalImpact(p, 4L);
                    assertStalePublicationRejected(p, 4L, 4L, 0);
                    em.getTransaction().commit();
                    try (var c = source.getConnection(); var s = c.createStatement();
                         var rows = s.executeQuery("select status from configuration_version where id in (1, 2, 4) order by id")) {
                        assertTrue(rows.next()); assertEquals("DRAFT", rows.getString(1));
                        assertTrue(rows.next()); assertEquals("PUBLISHED", rows.getString(1));
                        assertTrue(rows.next()); assertEquals("DRAFT", rows.getString(1));
                        assertFalse(rows.next());
                    }
                } finally {
                    if (em.getTransaction().isActive()) em.getTransaction().rollback();
                    em.close();
                }
            }
        }
    }

    @Test
    void applicabilitySectionCreationAndRuleReplacementRespectUnavailablePublication() throws Exception {
        try (var db = database()) {
            var source = db.source();
            fixture(source);
            familyCandidates(source, false);
            try (var c = source.getConnection(); var s = c.createStatement()) {
                s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('extra', 'Extra', 'SAFETY_CHECK', 0, now(), 1)");
                s.execute("SELECT setval(pg_get_serial_sequence('configuration_section', 'id'), 100)");
                s.execute("SELECT setval(pg_get_serial_sequence('rule', 'id'), 100)");
            }
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
                var em = factory.createEntityManager();
                try (var cdi = org.mockito.Mockito.mockStatic(jakarta.enterprise.inject.spi.CDI.class)) {
                    var identity = mock(nl.saxion.e6.recondition.security.SecurityIdentity.class);
                    org.mockito.Mockito.when(identity.getRealUser()).thenReturn(em.find(nl.saxion.e6.recondition.domain.entity.User.class, 1L));
                    jakarta.enterprise.inject.spi.CDI<Object> container = mock(jakarta.enterprise.inject.spi.CDI.class);
                    jakarta.enterprise.inject.Instance<nl.saxion.e6.recondition.security.SecurityIdentity> identities = mock(jakarta.enterprise.inject.Instance.class);
                    org.mockito.Mockito.when(identities.isResolvable()).thenReturn(true);
                    org.mockito.Mockito.when(identities.get()).thenReturn(identity);
                    org.mockito.Mockito.doReturn(identities).when(container).select(nl.saxion.e6.recondition.security.SecurityIdentity.class);
                    cdi.when(jakarta.enterprise.inject.spi.CDI::current).thenReturn(container);
                    var p = publisher(em);
                    assertRevisionInvalidates(em, p, () -> p.service().updateVersionSettings(1L,
                            em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, 1L).getVersion(), false, null));
                    assertRevisionInvalidates(em, p, () -> p.service().createSection(1L,
                            new nl.saxion.e6.recondition.service.dto.SectionWriteRequest("extra",
                                    nl.saxion.e6.recondition.domain.OverrideModeType.MERGE, true, 1, java.util.List.of(1L), null)));
                    assertRevisionInvalidates(em, p, () -> p.service().updateRule(1L, 1L,
                            new nl.saxion.e6.recondition.service.dto.RuleWriteRequest("draft",
                                    nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE, "Changed", null, true, null, 0)));
                } finally {
                    if (em.getTransaction().isActive()) em.getTransaction().rollback();
                    em.close();
                }
            }
        }
    }

    private static void assertRevisionInvalidates(EntityManager em, Publisher publisher, Runnable mutation) {
        em.getTransaction().begin();
        int revision = em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, 1L).getVersion();
        var review = publisher.impact().calculate(1L);
        em.getTransaction().commit();
        em.clear();
        em.getTransaction().begin();
        mutation.run();
        em.getTransaction().commit();
        em.clear();
        em.getTransaction().begin();
        assertTrue(em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, 1L).getVersion() > revision);
        assertGlobalImpact(publisher, 1L);
        var error = assertThrows(PublicationConflictException.class, () -> publisher.service().publish(1L, 1L, revision, review.fingerprint(), true));
        assertEquals(PublicationConflictException.Code.STALE_REPORT, error.code());
        em.getTransaction().rollback();
        em.clear();
    }

    private static void familyCandidates(DataSource source, boolean removal) throws Exception {
        try (var c = source.getConnection(); var s = c.createStatement()) {
            s.execute("UPDATE configuration_set SET device_type_id = null, device_family_id = 1 WHERE id = 1");
            if (!removal) s.execute("UPDATE configuration_version SET status = 'RETIRED' WHERE id = 2");
            s.execute("INSERT INTO configuration_set(id, device_family_id, scope_type, display_name, created_at, created_by) VALUES (4, 1, 'GLOBAL', 'other', now(), 1)");
            s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, created_at, created_by) VALUES (4, 4, 1, 'DRAFT', 0, '1.0.0', now(), 1)");
            s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, record_version, created_at, created_by) VALUES (4, 4, 'check', 'MERGE', 0, now(), 1)");
            s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id) VALUES (4, 1)");
        }
    }

    private record Publisher(ConfigurationWriteService service, PublicationImpactService impact) {}

    private static PublicationImpactService.Report committedReview(jakarta.persistence.EntityManagerFactory factory, long id) throws Exception {
        var em = factory.createEntityManager();
        try {
            em.getTransaction().begin();
            var report = publisher(em).impact().calculate(id);
            em.getTransaction().commit();
            return report;
        } finally {
            if (em.getTransaction().isActive()) em.getTransaction().rollback();
            em.close();
        }
    }

    private static void assertPersistedState(DataSource source, String candidate, String previous, String risk) throws Exception {
        try (var c = source.getConnection(); var s = c.createStatement();
             var rows = s.executeQuery("select (select status from configuration_version where id = 1), (select status from configuration_version where id = 2), (select characteristic from risk_characteristic where id = 101)")) {
            assertTrue(rows.next());
            assertEquals(candidate, rows.getString(1));
            assertEquals(previous, rows.getString(2));
            assertEquals(risk, rows.getString(3));
            assertFalse(rows.next());
        }
    }

    private static Publisher publisher(EntityManager em) throws Exception {
        var service = new ConfigurationWriteService();
        var versions = inject(new ConfigurationVersionDao(), "em", em);
        var types = inject(new nl.saxion.e6.recondition.repository.DeviceTypeDao(), "em", em);
        var authorization = mock(ConfigurationAuthorization.class);
        org.mockito.Mockito.when(authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, null));
        var impact = new PublicationImpactService();
        impact.versions = versions;
        impact.types = types;
        impact.authorization = authorization;
        impact.resolver = resolver();
        inject(service, "publicationImpact", impact);
        inject(service, "versions", versions);
        inject(service, "sets", inject(new ConfigurationSetDao(), "em", em));
        inject(service, "sections", inject(new nl.saxion.e6.recondition.repository.ConfigurationSectionDao(), "em", em));
        inject(service, "links", inject(new nl.saxion.e6.recondition.repository.ConfigSectionRuleDao(), "em", em));
        inject(service, "definitions", inject(new nl.saxion.e6.recondition.repository.ConfigSectionDefinitionDao(), "em", em));
        inject(service, "ruleDao", inject(new nl.saxion.e6.recondition.repository.RuleDao(), "em", em));
        inject(service, "deviceTypes", types);
        inject(service, "authorization", authorization);
        return new Publisher(service, impact);
    }

    private static WorkflowSnapshotResolver resolver() throws Exception {
        return inject(new WorkflowSnapshotResolver(), "objectMapper", new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules());
    }

    private static void assertGlobalImpact(Publisher publisher, long versionId) {
        var report = publisher.impact().calculate(versionId);
        assertEquals(versionId, report.candidateId());
        assertTrue(report.availability().isEmpty());
        assertTrue(report.changes().isEmpty());
        assertTrue(report.newlyUnavailable().isEmpty());
        assertTrue(report.conflicts().isEmpty());
        assertEquals(64, report.fingerprint().length());
    }

    private static void assertStalePublicationRejected(Publisher publisher, long setId, long versionId, int revision) {
        var error = assertThrows(PublicationConflictException.class,
                () -> publisher.service().publish(setId, versionId, revision, "previous-review", true));
        assertEquals(PublicationConflictException.Code.STALE_REPORT, error.code());
    }

    private static PostgresTestDatabase database() throws Exception {
        String url = System.getenv("TEST_POSTGRES_URL");
        assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
        var db = new PostgresTestDatabase(url);
        Flyway.configure().dataSource(db.source()).locations("classpath:db/migration").load().migrate();
        db.clearSeedData();
        return db;
    }

    private static void fixture(DataSource source) throws Exception {
        try (var c = source.getConnection(); var s = c.createStatement()) {
            s.execute("INSERT INTO device_family(id) VALUES (1)");
            s.execute("INSERT INTO device_type(id, device_family) VALUES (1, 1)");
            s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
            s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE')");
            s.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, display_name, created_at, created_by) VALUES (1, 1, 'GLOBAL', 'test', now(), 1)");
            s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, created_at, created_by) VALUES (1, 1, 1, 'DRAFT', 0, now(), 1), (2, 1, 2, 'PUBLISHED', 0, now(), 1), (3, 1, 3, 'RETIRED', 0, now(), 1)");
            s.execute("UPDATE configuration_version SET schema_version = '1.0.0' WHERE id = 1");
            s.execute("INSERT INTO risk_characteristic(id, code, characteristic) VALUES (101, 'DRAFT_RISK', 'Draft'), (102, 'PUBLISHED_RISK', 'Published'), (103, 'RETIRED_RISK', 'Retired'), (104, 'UNUSED_RISK', 'Unused')");
            s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1)");
            s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, hazardous_answer, risk_characteristic_id, record_version, created_at, created_by) VALUES (1, 'Draft', 'draft', 'SAFETY_GATE', 'NO', 101, 0, now(), 1), (2, 'Published', 'published', 'SAFETY_GATE', 'NO', 102, 0, now(), 1), (3, 'Retired', 'retired', 'SAFETY_GATE', 'NO', 103, 0, now(), 1)");
            s.execute("UPDATE rule SET global = true WHERE id IN (1, 2, 3)");
            s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, record_version, created_at, created_by) VALUES (1, 1, 'check', 'MERGE', 0, now(), 1), (2, 2, 'check', 'MERGE', 0, now(), 1), (3, 3, 'check', 'MERGE', 0, now(), 1)");
            s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id) VALUES (1, 1), (2, 2), (3, 3)");
        }
    }

    private static RiskCharacteristicService service(EntityManager em) throws Exception {
        var service = new RiskCharacteristicService();
        inject(service, "risks", inject(new RiskCharacteristicDao(), "em", em));
        inject(service, "versions", inject(new ConfigurationVersionDao(), "em", em));
        return service;
    }

    private static <T> T inject(T target, String name, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
        return target;
    }

    private static int pid(EntityManager em) {
        return ((Number) em.createNativeQuery("select pg_backend_pid()").getSingleResult()).intValue();
    }

    private static void assertBlockedBy(DataSource source, int waiting, int blocker) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            try (var c = source.getConnection(); var s = c.prepareStatement("select ? = any(pg_blocking_pids(?))")) {
                s.setInt(1, blocker);
                s.setInt(2, waiting);
                try (var rows = s.executeQuery()) {
                    rows.next();
                    if (rows.getBoolean(1)) return;
                }
            }
            Thread.sleep(25);
        }
        throw new AssertionError("transaction did not wait for publication gate");
    }
}