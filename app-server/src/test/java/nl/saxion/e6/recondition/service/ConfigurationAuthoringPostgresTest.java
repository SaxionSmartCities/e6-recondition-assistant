package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import java.math.BigDecimal;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.PhotoRequiredType;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.support.JsonNodeConverter;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.EscalationPriority;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.HazardousAnswer;
import nl.saxion.e6.recondition.repository.*;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.dto.RuleWriteRequest;
import nl.saxion.e6.recondition.service.dto.SectionRuleWrite;
import nl.saxion.e6.recondition.service.dto.SectionWriteRequest;
import org.flywaydb.core.Flyway;
import org.hibernate.resource.beans.container.spi.BeanContainer;
import org.hibernate.resource.beans.container.spi.ContainedBean;
import org.hibernate.resource.beans.spi.BeanInstanceProducer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class ConfigurationAuthoringPostgresTest {
  private PostgresTestDatabase database;
  private EntityManagerFactory factory;
  private EntityManager em;
  private MockedStatic<CDI> cdi;
  private ConfigurationWriteService write;
  private ConfigurationReadService read;
  private PublicationImpactService impact;

  @BeforeEach
  void setUp() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    database = new PostgresTestDatabase(url);
    var source = database.source();
    Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
    database.clearSeedData();
    try (Connection connection = source.getConnection(); var sql = connection.createStatement()) {
      sql.execute("INSERT INTO device_family(id, standard) VALUES (1, false)");
      sql.execute("INSERT INTO device_type(id, device_family) VALUES (1, 1)");
      sql.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
      sql.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE')");
      sql.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, display_name, created_at, created_by) VALUES (1, 1, 'GLOBAL', 'Global', now(), 1)");
      sql.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, created_at, created_by) VALUES (100, 1, 1, 'DRAFT', 0, now(), 1)");
      sql.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('mixed', 'Mixed', 'INSPECTION', 0, now(), 1), ('empty', 'Empty', 'SAFETY_CHECK', 0, now(), 1)");
    }
    factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of(
        "jakarta.persistence.nonJtaDataSource", source, "hibernate.hbm2ddl.auto", "validate",
        "hibernate.resource.beans.container", new TestBeanContainer()));
    em = factory.createEntityManager();
    SecurityIdentity identity = mock(SecurityIdentity.class);
    User user = em.find(User.class, 1L);
    user.setRoles(Set.of("administrator"));
    when(identity.getRealUser()).thenReturn(user);
    CDI<Object> container = mock(CDI.class);
    Instance<SecurityIdentity> identities = mock(Instance.class);
    when(identities.isResolvable()).thenReturn(true);
    when(identities.get()).thenReturn(identity);
    doReturn(identities).when(container).select(SecurityIdentity.class);
    cdi = mockStatic(CDI.class);
    cdi.when(CDI::current).thenReturn(container);
    var authorization = new ConfigurationAuthorization();
    inject(authorization, "identity", identity);
    var versions = dao(new ConfigurationVersionDao());
    var rules = dao(new RuleDao());
    write = new ConfigurationWriteService();
    inject(write, "versions", versions);
    inject(write, "sets", dao(new ConfigurationSetDao()));
    inject(write, "deviceTypes", dao(new DeviceTypeDao()));
    inject(write, "deviceFamilies", dao(new DeviceFamilyDao()));
    inject(write, "definitions", dao(new ConfigSectionDefinitionDao()));
    inject(write, "sections", dao(new ConfigurationSectionDao()));
    inject(write, "links", dao(new ConfigSectionRuleDao()));
    inject(write, "ruleDao", rules);
    inject(write, "authorization", authorization);
    impact = new PublicationImpactService();
    impact.versions = versions;
    impact.types = dao(new DeviceTypeDao());
    impact.authorization = authorization;
    impact.resolver = new WorkflowSnapshotResolver();
    inject(write, "publicationImpact", impact);
    read = new ConfigurationReadService();
    inject(read, "versionDao", versions);
    inject(read, "ruleDao", rules);
    inject(read, "authorization", authorization);
  }

  @AfterEach
  void tearDown() throws Exception {
    if (em != null) {
      if (em.getTransaction().isActive()) em.getTransaction().rollback();
      em.close();
    }
    if (cdi != null) cdi.close();
    if (factory != null) factory.close();
    if (database != null) database.close();
  }

  @Test
  void duplicateFamilySetInOneLayerConflicts() {
    em.getTransaction().begin();
    write.createConfigurationSet(null, 1L, null, ConfigSetScopeType.GLOBAL, "first");
    assertEquals(409, assertThrows(jakarta.ws.rs.ClientErrorException.class,
        () -> write.createConfigurationSet(null, 1L, null, ConfigSetScopeType.GLOBAL, "second")).getResponse().getStatus());
    em.getTransaction().commit();
  }

  @Test
  void concurrentFamilySetCreationHasOneWinner() throws Exception {
    var firstCreated = new CountDownLatch(1);
    var secondReachedLock = new CountDownLatch(1);
    var executor = Executors.newFixedThreadPool(2);
    try {
      var first = executor.submit(() -> createFamilyInTransaction(firstCreated, secondReachedLock, true));
      assertTrue(firstCreated.await(10, TimeUnit.SECONDS), "first creation did not finish");
      var second = executor.submit(() -> createFamilyInTransaction(firstCreated, secondReachedLock, false));
      assertEquals(201, first.get(20, TimeUnit.SECONDS));
      assertEquals(409, second.get(20, TimeUnit.SECONDS));
      assertEquals(1L, ((Number) em.createNativeQuery(
          "SELECT count(*) FROM configuration_set WHERE device_family_id = 1 AND scope_type = 'GLOBAL'")
          .getSingleResult()).longValue());
    } finally {
      secondReachedLock.countDown();
      executor.shutdownNow();
      assertTrue(executor.awaitTermination(20, TimeUnit.SECONDS), "workers did not terminate");
    }
  }

  private int createFamilyInTransaction(CountDownLatch firstCreated, CountDownLatch secondReachedLock,
      boolean first) throws Exception {
    EntityManager worker = factory.createEntityManager();
    try (MockedStatic<CDI> workerCdi = mockStatic(CDI.class)) {
      SecurityIdentity identity = mock(SecurityIdentity.class);
      User user = worker.find(User.class, 1L);
      user.setRoles(Set.of("administrator"));
      when(identity.getRealUser()).thenReturn(user);
      CDI<Object> container = mock(CDI.class);
      Instance<SecurityIdentity> identities = mock(Instance.class);
      when(identities.isResolvable()).thenReturn(true);
      when(identities.get()).thenReturn(identity);
      doReturn(identities).when(container).select(SecurityIdentity.class);
      workerCdi.when(CDI::current).thenReturn(container);
      var authorization = new ConfigurationAuthorization();
      inject(authorization, "identity", identity);
      var families = new DeviceFamilyDao() {
        @Override
        public java.util.Optional<nl.saxion.e6.recondition.domain.entity.DeviceFamily> findForUpdate(Long id) {
          if (!first) secondReachedLock.countDown();
          return super.findForUpdate(id);
        }
      };
      // The inherited EntityManager field belongs to DeviceFamilyDao, not the anonymous subclass.
      var field = DeviceFamilyDao.class.getDeclaredField("em");
      field.setAccessible(true);
      field.set(families, worker);
      var sets = new ConfigurationSetDao();
      inject(sets, "em", worker);
      var service = new ConfigurationWriteService();
      inject(service, "deviceFamilies", families);
      inject(service, "sets", sets);
      inject(service, "authorization", authorization);
      worker.getTransaction().begin();
      try {
        service.createConfigurationSet(null, 1L, null, ConfigSetScopeType.GLOBAL, "concurrent");
        if (first) {
          firstCreated.countDown();
          assertTrue(secondReachedLock.await(10, TimeUnit.SECONDS), "second creation did not reach lock");
        }
        worker.getTransaction().commit();
        return 201;
      } catch (jakarta.ws.rs.ClientErrorException ex) {
        worker.getTransaction().rollback();
        return ex.getResponse().getStatus();
      } finally {
        if (worker.getTransaction().isActive()) worker.getTransaction().rollback();
      }
    } finally {
      worker.close();
    }
  }

  @Test
  void typeSettingsRoundTripAndAdvanceRevision() {
    em.getTransaction().begin();
    var result = write.updateVersionSettings(100L, 0, null, false);
    assertEquals(1, result.recordVersion());
    commitAndReload();
    var version = read.getVersion(100L);
    assertEquals(false, version.getTypeUsesFamily());
    assertNull(version.getFamilyOnlyStart());
    assertEquals(1, version.getRecordVersion());
  }

  @Test
  void familyDraftCopiesSettingsAndPublishes() throws Exception {
    em.getTransaction().begin();
    em.createNativeQuery("INSERT INTO configuration_set(id, device_family_id, scope_type, display_name, created_at, created_by) VALUES (10, 1, 'GLOBAL', 'Family', now(), 1)").executeUpdate();
    em.createNativeQuery("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, family_only_start, type_uses_family, created_at, created_by) VALUES (101, 10, 1, 'PUBLISHED', 0, false, false, now(), 1)").executeUpdate();
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
    var copy = write.createDraft(10L, 101L);
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
    var draft = em.find(ConfigurationVersion.class, copy.id());
    assertEquals(ConfigVersionStateType.DRAFT, draft.getStatus());
    assertFalse(draft.getFamilyOnlyStart());
    assertFalse(draft.getTypeUsesFamily());
    assertThrows(jakarta.ws.rs.BadRequestException.class, () -> write.publish(10L, copy.id(), 0, "", true));
    var report = impact.calculate(copy.id());
    write.publish(10L, copy.id(), 0, report.fingerprint(), true);
    em.getTransaction().commit();
    em.clear();
    var published = em.find(ConfigurationVersion.class, 101L);
    draft = em.find(ConfigurationVersion.class, copy.id());
    assertEquals(ConfigVersionStateType.RETIRED, published.getStatus());
    assertFalse(published.getFamilyOnlyStart());
    assertFalse(published.getTypeUsesFamily());
    assertEquals(ConfigVersionStateType.PUBLISHED, draft.getStatus());
    assertFalse(draft.getFamilyOnlyStart());
    assertFalse(draft.getTypeUsesFamily());
  }

  @Test
  void authoringRoundTripsMixedWeightedRulesAndEmptySection() {
    em.getTransaction().begin();
    var safety = write.createRule(100L, new RuleWriteRequest("safety", RuleType.SAFETY_GATE,
        "Safety", "hazard", true, null, null, HazardousAnswer.NO, EscalationPriority.URGENT),
        new ConfigurationWriteService.RuleExecutionSettings(true, false, "instructions",
            PhotoRequiredType.YES, "Stop", false, true));
    var inspection = write.createRule(100L, new RuleWriteRequest("inspection", RuleType.INSPECTION_POINT,
        "Inspection", null, true, null, null));
    var mixed = write.createSection(100L, section("mixed", null, "0", "8", false,
        List.of(new SectionRuleWrite(safety.id(), BigDecimal.ZERO),
            new SectionRuleWrite(inspection.id(), new BigDecimal("2.5")))));
    write.createSection(100L, new SectionWriteRequest("empty", OverrideModeType.MERGE,
        false, 1, List.of(), null));
    commitAndReload();

    var version = read.getVersion(100L);
    var first = version.getSections().getFirst();
    assertEquals(mixed.id(), first.getId());
    assertDecimal("0", first.getScoreLowerCutoff());
    assertDecimal("8", first.getScoreUpperCutoff());
    assertEquals(false, first.getScrapOnAllScoredRulesFail());
    assertEquals(List.of(safety.id(), inspection.id()), first.getRules().stream().map(l -> l.getRule().getId()).toList());
    assertEquals(List.of(0, 1), first.getRules().stream().map(l -> l.getSortOrder()).toList());
    assertDecimal("0", first.getRules().get(0).getScoreWeight());
    assertDecimal("2.5", first.getRules().get(1).getScoreWeight());
    var rule = first.getRules().getFirst().getRule();
    assertEquals("NO", rule.getHazardousAnswer().name());
    assertEquals("URGENT", rule.getSafetyPriority().name());
    assertEquals(true, rule.getSafetyRelated());
    assertEquals(true, rule.getLockJobOnUnacceptableOutcome());
    assertEquals(false, rule.getFixable());
    assertEquals("instructions", rule.getCorrectiveAction());
    assertEquals("Stop", rule.getLockedOutcomeMessage());
    assertEquals("YES", rule.getPhotoRequired().name());
    assertTrue(version.getSections().get(1).getRules().isEmpty());
    assertNull(version.getSections().get(1).getScoreLowerCutoff());

    var updated = write.updateSection(100L, mixed.id(), section("mixed", mixed.recordVersion(), "1.25", "9", false,
        List.of(new SectionRuleWrite(inspection.id(), new BigDecimal("7.5")),
            new SectionRuleWrite(safety.id(), null))));
    commitAndReload();
    var after = read.getVersion(100L).getSections().getFirst();
    assertEquals(updated.recordVersion(), after.getRecordVersion());
    assertDecimal("1.25", after.getScoreLowerCutoff());
    assertDecimal("9", after.getScoreUpperCutoff());
    assertEquals(false, after.getScrapOnAllScoredRulesFail());
    assertEquals(List.of(inspection.id(), safety.id()), after.getRules().stream().map(l -> l.getRule().getId()).toList());
    assertDecimal("7.5", after.getRules().getFirst().getScoreWeight());
    assertNull(after.getRules().get(1).getScoreWeight());

    write.updateSection(100L, mixed.id(), new SectionWriteRequest("mixed", OverrideModeType.MERGE,
        true, 0, List.of(inspection.id(), safety.id()), updated.recordVersion(),
        null, null, null, null, true));
    commitAndReload();
    var cleared = read.getVersion(100L).getSections().getFirst();
    assertNull(cleared.getScoreLowerCutoff());
    assertNull(cleared.getScoreUpperCutoff());
    assertEquals(false, cleared.getScrapOnAllScoredRulesFail());
  }

  private static SectionWriteRequest section(String key, Integer token, String lower, String upper,
      boolean scrap, List<SectionRuleWrite> links) {
    return new SectionWriteRequest(key, OverrideModeType.MERGE, true, 0, null, token,
        new BigDecimal(lower), new BigDecimal(upper), scrap, links);
  }

  private void commitAndReload() {
    em.getTransaction().commit();
    em.clear();
    em.getTransaction().begin();
  }

  private static void assertDecimal(String expected, BigDecimal actual) {
    assertNotNull(actual);
    assertEquals(0, new BigDecimal(expected).compareTo(actual));
  }

  private <T> T dao(T dao) throws Exception {
    inject(dao, "em", em);
    return dao;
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
        public Class<B> getBeanClass() { return type; }
        public B getBeanInstance() { return bean; }
      };
    }
    @Override
    public <B> ContainedBean<B> getBean(String name, Class<B> type, LifecycleOptions options, BeanInstanceProducer producer) {
      return getBean(type, options, producer);
    }
    @Override
    public void stop() {}
  }
}
