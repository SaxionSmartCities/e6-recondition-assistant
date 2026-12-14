package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import jakarta.ws.rs.BadRequestException;

import java.sql.Connection;
import java.util.Map;
import java.util.Set;

import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.Rule;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristic;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.service.dto.SectionWriteRequest;
import nl.saxion.e6.recondition.service.dto.RuleWriteRequest;
import jakarta.ws.rs.ClientErrorException;
import nl.saxion.e6.recondition.domain.support.JsonNodeConverter;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.ConfigurationAuthorization;
import nl.saxion.e6.recondition.service.ConfigurationWriteService;
import org.flywaydb.core.Flyway;
import org.hibernate.resource.beans.container.spi.BeanContainer;
import org.hibernate.resource.beans.container.spi.ContainedBean;
import org.hibernate.resource.beans.spi.BeanInstanceProducer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.postgresql.ds.PGSimpleDataSource;

class DraftCopyPostgresTest {
    private PGSimpleDataSource source;
    private nl.saxion.e6.recondition.PostgresTestDatabase database;
    private EntityManagerFactory factory;
    private EntityManager em;
    private MockedStatic<CDI> cdi;
    private ConfigurationWriteService service;

    @BeforeEach
    void setUp() throws Exception {
        String url = System.getenv("TEST_POSTGRES_URL");
        assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
        database = new nl.saxion.e6.recondition.PostgresTestDatabase(url);
        source = database.source();
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
        database.clearSeedData();
        sql("INSERT INTO device_family(id) VALUES (1)");
        sql("INSERT INTO device_type(id, device_family) VALUES (1, 1), (2, 1)");
        sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
        sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE')");
        sql("INSERT INTO configuration_set(id, device_type_id, scope_type, display_name, created_at, created_by) VALUES (1, 1, 'GLOBAL', 'one', now(), 1), (2, 2, 'GLOBAL', 'two', now(), 1)");
        sql("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, created_at, created_by) VALUES (100, 1, 4, 'PUBLISHED', 0, now(), 1), (200, 2, 9, 'DRAFT', 0, now(), 1)");
        sql("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('a', 'A', 'SAFETY_CHECK', 0, now(), 1), ('b', 'B', 'SAFETY_CHECK', 0, now(), 1)");
        sql("INSERT INTO rule(id, display_name, rule_key, rule_type, hazardous_answer, record_version, created_at, created_by) VALUES (10, 'R1', 'r1', 'SAFETY_GATE', 'NO', 0, now(), 1), (11, 'R2', 'r2', 'SAFETY_GATE', 'NO', 0, now(), 1)");
        sql("UPDATE rule SET global = false");
        sql("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, required, sort_order, record_version, created_at, created_by) VALUES (100, 100, 'a', 'MERGE', true, 8, 0, now(), 1), (101, 100, 'b', 'REPLACE', false, 2, 0, now(), 1), (200, 200, 'a', 'REPLACE', true, 99, 0, now(), 1)");
        sql("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (100, 10, 7), (100, 11, 3), (200, 10, 99)");
        factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source, "hibernate.hbm2ddl.auto", "validate", "hibernate.resource.beans.container", new TestBeanContainer()));
        em = factory.createEntityManager();
        SecurityIdentity identity = mock(SecurityIdentity.class);
        User user = em.find(User.class, 1L);
        user.setRoles(Set.of("administrator"));
        when(identity.getRealUser()).thenReturn(user);
        ConfigurationAuthorization authorization = new ConfigurationAuthorization();
        inject(authorization, "identity", identity);
        CDI<Object> container = mock(CDI.class);
        Instance<SecurityIdentity> identities = mock(Instance.class);
        when(identities.isResolvable()).thenReturn(true);
        when(identities.get()).thenReturn(identity);
        doReturn(identities).when(container).select(SecurityIdentity.class);
        cdi = mockStatic(CDI.class);
        cdi.when(CDI::current).thenReturn(container);
        ConfigurationVersionDao dao = new ConfigurationVersionDao();
        inject(dao, "em", em);
        service = new ConfigurationWriteService();
        ConfigurationSetDao sets = new ConfigurationSetDao();
        inject(sets, "em", em);
        inject(service, "sets", sets);
        ConfigSectionDefinitionDao definitions = new ConfigSectionDefinitionDao();
        inject(definitions, "em", em);
        inject(service, "definitions", definitions);
        DeviceFamilyDao families = new DeviceFamilyDao();
        inject(families, "em", em);
        inject(service, "deviceFamilies", families);
        DeviceTypeDao deviceTypes = new DeviceTypeDao();
        inject(deviceTypes, "em", em);
        inject(service, "deviceTypes", deviceTypes);
        OrganizationDao organizations = new OrganizationDao();
        inject(organizations, "em", em);
        inject(service, "organizations", organizations);
        inject(service, "versions", dao);
        ConfigurationSectionDao sections = new ConfigurationSectionDao();
        inject(sections, "em", em);
        ConfigSectionRuleDao links = new ConfigSectionRuleDao();
        inject(links, "em", em);
        inject(service, "sections", sections);
        inject(service, "links", links);
        RuleDao rules = new RuleDao();
        inject(rules, "em", em);
        inject(service, "ruleDao", rules);
        RiskCharacteristicDao riskCharacteristics = new RiskCharacteristicDao();
        inject(riskCharacteristics, "em", em);
        inject(service, "riskCharacteristics", riskCharacteristics);
        inject(service, "authorization", authorization);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (em != null) {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
        }
        if (cdi != null) {
            cdi.close();
        }
        if (factory != null) {
            factory.close();
        }
        if (database != null) {
            database.close();
        }
    }

    @Test
    void ruleCloneRepointsEveryDraftLinkAndRollbackRestoresThem() throws Exception {
        sql("UPDATE rule SET global = true WHERE id = 10");
        sql("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, record_version, created_at, created_by) VALUES (201, 200, 'b', 'MERGE', 0, now(), 1)");
        sql("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (201, 10, 4)");
        var request = new RuleWriteRequest(null, RuleType.SAFETY_GATE, "Edited", null, true, null, 0);
        em.getTransaction().begin();
        var result = service.updateRule(200L, 10L, request);
        em.flush();
        em.clear();
        assertEquals("Edited", em.find(Rule.class, result.id()).getDisplayName());
        assertEquals("r1", em.find(Rule.class, result.id()).getRuleKey());
        assertEquals("R1", em.find(Rule.class, 10L).getDisplayName());
        assertEquals(2L, em.createQuery("select count(l) from ConfigSectionRule l where l.rule.id = :id", Long.class).setParameter("id", result.id()).getSingleResult());
        assertEquals(java.util.List.of(99, 4), em.createQuery("select l.sortOrder from ConfigSectionRule l where l.rule.id = :id order by l.configurationSection.id", Integer.class).setParameter("id", result.id()).getResultList());
        assertEquals(1, em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationSection.class, 200L).getVersion());
        assertEquals(1, em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationSection.class, 201L).getVersion());
        assertEquals(1L, em.createQuery("select count(l) from ConfigSectionRule l where l.rule.id = 10 and l.configurationSection.configurationVersion.id = 100", Long.class).getSingleResult());
        em.getTransaction().rollback();
        em.clear();
        assertEquals(null, em.find(Rule.class, result.id()));
        assertEquals(2L, em.createQuery("select count(l) from ConfigSectionRule l where l.rule.id = 10 and l.configurationSection.configurationVersion.id = 200", Long.class).getSingleResult());
    }

    @Test
    void riskCharacteristicCanBeSharedAndIsProtectedByForeignKey() throws Exception {
        sql("INSERT INTO risk_characteristic(id, code, characteristic) VALUES (99999, 'TEST-RISK', 'Test risk')");
        em.getTransaction().begin();
        RiskCharacteristic risk = em.find(RiskCharacteristic.class, 99999L);
        em.find(Rule.class, 10L).setRiskCharacteristic(risk);
        em.find(Rule.class, 11L).setRiskCharacteristic(risk);
        em.getTransaction().commit();
        em.clear();
        assertEquals(99999L, em.find(Rule.class, 10L).getRiskCharacteristic().getId());
        assertEquals(2, scalar("SELECT count(*) FROM rule WHERE risk_characteristic_id = 99999"));
        assertThrows(java.sql.SQLException.class, () -> sql("UPDATE rule SET risk_characteristic_id = 99998 WHERE id = 10"));
        em.getTransaction().begin();
        em.find(Rule.class, 10L).setRiskCharacteristic(null);
        em.getTransaction().commit();
        assertEquals(1, scalar("SELECT count(*) FROM rule WHERE id = 10 AND risk_characteristic_id IS NULL"));
    }

    @Test
    void migrationRemovesRuleColumnsButRetainsConfigurationVersionColumns() throws Exception {
        assertEquals(0, scalar("SELECT count(*) FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'rule' AND column_name IN ('metadata', 'schema_version')"));
        assertEquals(2, scalar("SELECT count(*) FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'configuration_version' AND column_name IN ('metadata', 'schema_version')"));
    }

    @Test
    void ruleReplacementDatabaseFailureRollsBackCloneAndLinks() throws Exception {
        sql("UPDATE rule SET global = true WHERE id = 10");
        sql("CREATE FUNCTION reject_rule_link() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.rule_id <> 10 THEN RAISE EXCEPTION 'injected rule link failure'; END IF; RETURN NEW; END $$");
        sql("CREATE TRIGGER reject_rule_link BEFORE INSERT ON config_section_rule FOR EACH ROW EXECUTE FUNCTION reject_rule_link()");
        em.getTransaction().begin();
        assertThrows(RuntimeException.class, () -> service.updateRule(200L, 10L,
                new RuleWriteRequest(null, RuleType.SAFETY_GATE, "Edited", null, true, null, 0)));
        em.getTransaction().rollback();
        assertEquals(2, scalar("SELECT count(*) FROM rule"));
        assertEquals(1, scalar("SELECT count(*) FROM config_section_rule WHERE configuration_section_id = 200 AND rule_id = 10"));
        assertEquals(0, scalar("SELECT record_version FROM configuration_section WHERE id = 200"));
    }

    @Test
    void concurrentDraftLockWaitsForRuleEditAndObservesReplacement() throws Exception {
        sql("UPDATE rule SET global = true WHERE id = 10");
        var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        var started = new java.util.concurrent.CountDownLatch(1);
        try {
            em.getTransaction().begin();
            var result = service.updateRule(200L, 10L,
                    new RuleWriteRequest(null, RuleType.SAFETY_GATE, "Edited", null, true, null, 0));
            var concurrent = executor.submit(() -> {
                try (Connection connection = source.getConnection(); var statement = connection.createStatement()) {
                    connection.setAutoCommit(false);
                    started.countDown();
                    statement.executeQuery("SELECT id FROM configuration_version WHERE id = 200 FOR UPDATE").close();
                    try (var rows = statement.executeQuery("SELECT rule_id FROM config_section_rule WHERE configuration_section_id = 200")) {
                        assertTrue(rows.next());
                        long ruleId = rows.getLong(1);
                        connection.commit();
                        return ruleId;
                    }
                }
            });
            assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS));
            assertThrows(java.util.concurrent.TimeoutException.class,
                    () -> concurrent.get(300, java.util.concurrent.TimeUnit.MILLISECONDS));
            em.getTransaction().commit();
            assertEquals(result.id(), concurrent.get(5, java.util.concurrent.TimeUnit.SECONDS));
            em.clear();
            em.getTransaction().begin();
            assertThrows(jakarta.ws.rs.NotFoundException.class, () -> service.updateRule(200L, 10L,
                    new RuleWriteRequest(null, RuleType.SAFETY_GATE, "Stale", null, true, null, 0)));
            em.getTransaction().rollback();
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            executor.shutdownNow();
            executor.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS);
        }
    }

    @Test
    void metadataRoundTripsWithDefaultJdbcBinding() throws Exception {
        em.getTransaction().begin();
        ConfigurationVersion version = em.find(ConfigurationVersion.class, 100L);
        version.setMetadata(Map.of("nested", Map.of("enabled", true), "count", 3));
        ConfigurationVersion insertedVersion = new ConfigurationVersion();
        insertedVersion.setConfigurationSet(version.getConfigurationSet());
        insertedVersion.setVersionNumber(5);
        insertedVersion.setStatus(ConfigVersionStateType.DRAFT);
        insertedVersion.setMetadata(Map.of("inserted", true));
        em.persist(insertedVersion);
        em.getTransaction().commit();
        em.clear();
        assertEquals(Map.of("nested", Map.of("enabled", true), "count", 3), em.find(ConfigurationVersion.class, 100L).getMetadata());
        assertEquals(1, scalar("SELECT count(*) FROM configuration_version WHERE id = 100 AND jsonb_typeof(metadata) = 'object' AND metadata->'nested'->>'enabled' = 'true'"));
        assertEquals(Map.of("inserted", true), em.find(ConfigurationVersion.class, insertedVersion.getId()).getMetadata());
        assertEquals(1, scalar("SELECT count(*) FROM configuration_version WHERE version_number = 5 AND jsonb_typeof(metadata) = 'object'"));
        em.getTransaction().begin();
        em.find(ConfigurationVersion.class, 100L).setMetadata(null);
        em.getTransaction().commit();
        assertEquals(1, scalar("SELECT count(*) FROM configuration_version WHERE id = 100 AND metadata IS NULL"));
    }

    @Test
    void copiesFamilySettingsAndDefaultsEmptyFamilyDraft() throws Exception {
        sql("INSERT INTO configuration_set(id, device_family_id, scope_type, display_name, created_at, created_by) VALUES (3, 1, 'GLOBAL', 'family', now(), 1)");
        sql("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, created_at, created_by, family_only_start, type_uses_family) VALUES (300, 3, 1, 'PUBLISHED', 0, now(), 1, false, false)");
        em.getTransaction().begin();
        var copy = service.createDraft(3L, 300L);
        var empty = service.createDraft(3L, null);
        em.getTransaction().commit();
        em.clear();
        var cloned = em.find(ConfigurationVersion.class, copy.id());
        var blank = em.find(ConfigurationVersion.class, empty.id());
        assertFalse(cloned.getFamilyOnlyStart());
        assertFalse(cloned.getTypeUsesFamily());
        assertTrue(blank.getFamilyOnlyStart());
        assertTrue(blank.getTypeUsesFamily());
        em.getTransaction().begin();
        cloned.setFamilyOnlyStart(true);
        cloned.setTypeUsesFamily(true);
        em.getTransaction().commit();
        em.clear();
        assertFalse(em.find(ConfigurationVersion.class, 300L).getFamilyOnlyStart());
        assertFalse(em.find(ConfigurationVersion.class, 300L).getTypeUsesFamily());
    }

    @Test
    void copiesSectionsAndLinksWithoutTouchingSourceOrOtherSet() throws Exception {
        em.getTransaction().begin();
        var draft = service.createDraft(1L, 100L);
        em.getTransaction().commit();
        assertEquals(5, draft.versionNumber());
        assertEquals(2, scalar("SELECT count(*) FROM configuration_section WHERE configuration_version_id = " + draft.id()));
        assertEquals(2, scalar("SELECT count(*) FROM configuration_section c JOIN config_section_rule l ON l.configuration_section_id = c.id WHERE c.configuration_version_id = " + draft.id()));
        assertEquals(2, scalar("SELECT count(*) FROM configuration_section c JOIN configuration_section o ON o.section_definition = c.section_definition AND o.configuration_version_id = 100 WHERE c.configuration_version_id = " + draft.id() + " AND c.id <> o.id AND c.override_mode = o.override_mode AND c.required = o.required AND c.sort_order = o.sort_order"));
        assertEquals(2, scalar("SELECT count(*) FROM configuration_section c JOIN config_section_rule l ON l.configuration_section_id = c.id JOIN configuration_section o ON o.section_definition = c.section_definition AND o.configuration_version_id = 100 JOIN config_section_rule ol ON ol.configuration_section_id = o.id AND ol.rule_id = l.rule_id AND ol.sort_order = l.sort_order WHERE c.configuration_version_id = " + draft.id()));
        assertEquals(1, scalar("SELECT count(*) FROM configuration_version WHERE id = 100 AND status = 'PUBLISHED' AND version_number = 4"));
        assertEquals(1, scalar("SELECT count(*) FROM configuration_section WHERE id = 200 AND configuration_version_id = 200 AND sort_order = 99"));
    }

    @Test
    void rejectsSourceFromAnotherSetWithoutWriting() throws Exception {
        em.getTransaction().begin();
        assertThrows(BadRequestException.class, () -> service.createDraft(1L, 200L));
        em.getTransaction().rollback();
        assertEquals(2, scalar("SELECT count(*) FROM configuration_version"));
        assertEquals(3, scalar("SELECT count(*) FROM configuration_section"));
        assertEquals(3, scalar("SELECT count(*) FROM config_section_rule"));
    }

    @Test
    void databaseFailureDuringLinkCopyRollsBackDraftAndSections() throws Exception {
        sql("CREATE FUNCTION reject_copy() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.configuration_section_id NOT IN (100, 200) THEN RAISE EXCEPTION 'injected link failure'; END IF; RETURN NEW; END $$");
        sql("CREATE TRIGGER reject_copy BEFORE INSERT ON config_section_rule FOR EACH ROW EXECUTE FUNCTION reject_copy()");
        em.getTransaction().begin();
        RuntimeException failure = assertThrows(RuntimeException.class, () -> service.createDraft(1L, 100L));
        Throwable cause = failure;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        assertTrue(cause.getMessage().contains("injected link failure"));
        em.getTransaction().rollback();
        assertEquals(2, scalar("SELECT count(*) FROM configuration_version"));
        assertEquals(3, scalar("SELECT count(*) FROM configuration_section"));
        assertEquals(3, scalar("SELECT count(*) FROM config_section_rule"));
    }

    @Test
    void sectionWritesPersistOrderReuseAndLinkOnlyToken() throws Exception {
        sql("UPDATE rule SET global = true WHERE id IN (10, 11)");
        em.getTransaction().begin();
        var first = service.createSection(200L, new SectionWriteRequest("b", OverrideModeType.MERGE, true, 4, java.util.List.of(11L, 10L), null));
        em.getTransaction().commit();
        assertEquals(1, scalar("SELECT count(*) FROM config_section_rule WHERE configuration_section_id = " + first.id() + " AND rule_id = 11 AND sort_order = 0"));
        assertEquals(1, scalar("SELECT count(*) FROM config_section_rule WHERE configuration_section_id = " + first.id() + " AND rule_id = 10 AND sort_order = 1"));
        assertEquals(3, scalar("SELECT count(*) FROM config_section_rule WHERE rule_id = 10"));
        em.clear();
        em.getTransaction().begin();
        var updated = service.updateSection(200L, first.id(), new SectionWriteRequest("b", OverrideModeType.MERGE, true, 4, java.util.List.of(10L), first.recordVersion()));
        em.getTransaction().commit();
        assertEquals(first.recordVersion() + 1, updated.recordVersion());
        assertEquals(1, scalar("SELECT count(*) FROM config_section_rule WHERE configuration_section_id = " + first.id() + " AND rule_id = 10 AND sort_order = 0"));
        em.clear();
        em.getTransaction().begin();
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.updateSection(200L, first.id(), new SectionWriteRequest("b", OverrideModeType.MERGE, true, 4, java.util.List.of(), first.recordVersion()))).getResponse().getStatus());
        em.getTransaction().rollback();
    }

    private void sql(String query) throws Exception {
        try (Connection connection = source.getConnection(); var statement = connection.createStatement()) {
            statement.execute(query);
        }
    }

    private long scalar(String query) throws Exception {
        try (Connection connection = source.getConnection(); var statement = connection.createStatement(); var result = statement.executeQuery(query)) {
            assertTrue(result.next());
            return result.getLong(1);
        }
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static class TestBeanContainer implements BeanContainer {
        @Override
        public <B> ContainedBean<B> getBean(Class<B> type, LifecycleOptions options, BeanInstanceProducer producer) {
            B bean = producer.produceBeanInstance(type);
            if (bean instanceof JsonNodeConverter) {
                try {
                    inject(bean, "objectMapper", new ObjectMapper());
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }
            return new ContainedBean<>() {
                public Class<B> getBeanClass() {
                    return type;
                }

                public B getBeanInstance() {
                    return bean;
                }
            };
        }

        @Override
        public <B> ContainedBean<B> getBean(String name, Class<B> type, LifecycleOptions options, BeanInstanceProducer producer) {
            return getBean(type, options, producer);
        }

        @Override
        public void stop() {
        }
    }
}