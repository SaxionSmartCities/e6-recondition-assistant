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
    void riskUpdateCommitsBeforeWaitingPublication() throws Exception {
        try (var db = database()) {
            var source = db.source();
            fixture(source);
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
                 var executor = Executors.newSingleThreadExecutor()) {
                var updater = factory.createEntityManager();
                try {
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
                            var publisher = new ConfigurationWriteService();
                            inject(publisher, "versions", inject(new ConfigurationVersionDao(), "em", em));
                            inject(publisher, "sets", inject(new ConfigurationSetDao(), "em", em));
                            inject(publisher, "authorization", mock(ConfigurationAuthorization.class));
                            publisher.publish(1L, 1L, 0);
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
                            () -> service(updater).update(101L, "DRAFT_RISK", "Too late", null, null)).getResponse().getStatus());
                    updater.getTransaction().rollback();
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
                    publisher.getTransaction().begin();
                    var versions = inject(new ConfigurationVersionDao(), "em", publisher);
                    versions.lockPublicationGate();
                    publisher.createNativeQuery("update configuration_version set status = 'RETIRED' where id = 2").executeUpdate();
                    publisher.createNativeQuery("update configuration_version set status = 'PUBLISHED', published_at = now() where id = 1").executeUpdate();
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
                } finally {
                    if (publisher.getTransaction().isActive()) publisher.getTransaction().rollback();
                    publisher.close();
                }
            }
        }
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
            s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, risk_characteristic_id, record_version, created_at, created_by) VALUES (1, 'Draft', 'draft', 'SAFETY_GATE', 101, 0, now(), 1), (2, 'Published', 'published', 'SAFETY_GATE', 102, 0, now(), 1), (3, 'Retired', 'retired', 'SAFETY_GATE', 103, 0, now(), 1)");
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