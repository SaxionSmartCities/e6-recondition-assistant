package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.domain.support.JsonNodeConverter;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.RuleDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.flywaydb.core.Flyway;
import org.hibernate.resource.beans.container.spi.BeanContainer;
import org.hibernate.resource.beans.container.spi.ContainedBean;
import org.hibernate.resource.beans.spi.BeanInstanceProducer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

class ConfigurationReadServicePostgresTest {
  private PGSimpleDataSource source;
  private String schema;
  private EntityManagerFactory factory;
  private EntityManager em;
  private ConfigurationReadService service;
  private User user;

  @BeforeEach
  void setUp() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    source = new PGSimpleDataSource();
    source.setURL(url);
    source.setUser(System.getenv("TEST_POSTGRES_USER"));
    source.setPassword(System.getenv("TEST_POSTGRES_PASSWORD"));
    schema = "read_test_" + UUID.randomUUID().toString().replace("-", "");
    sql("CREATE SCHEMA " + schema);
    source.setCurrentSchema(schema);
    Flyway.configure().dataSource(source).defaultSchema(schema)
        .locations("classpath:db/migration").load().migrate();
    sql("INSERT INTO device_family(id) VALUES (1), (2)");
    sql("INSERT INTO device_type(id, device_family) VALUES (1, 1)");
    sql("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'one', 'One', 'one.test', 'one', 'ACTIVE', 0), (2, 'two', 'Two', 'two.test', 'two', 'ACTIVE', 0)");
    sql("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE')");
    sql("INSERT INTO configuration_set(id, device_type_id, organization_id, scope_type, display_name, record_version, created_at, created_by) VALUES (1, 1, NULL, 'GLOBAL', 'Global', 2, now(), 1), (2, 1, 1, 'ORGANIZATION', 'Own', 3, now(), 1), (3, 1, 2, 'ORGANIZATION', 'Other', 4, now(), 1)");
    sql("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, created_at, created_by) VALUES (10, 1, 1, 'PUBLISHED', 5, now(), 1), (11, 1, 2, 'DRAFT', 6, now(), 1), (20, 2, 1, 'DRAFT', 7, now(), 1), (30, 3, 1, 'DRAFT', 8, now(), 1)");
    sql("INSERT INTO config_section_definition(section_key, display_name, rule_type, record_version, created_at, created_by) VALUES ('a', 'A', 'SAFETY_GATE', 0, now(), 1), ('b', 'B', 'SAFETY_GATE', 0, now(), 1)");
    sql("INSERT INTO rule(id, display_name, rule_key, rule_type, organization_id, device_family_id, global, record_version, created_at, created_by) VALUES (10, 'Global', 'global', 'SAFETY_GATE', NULL, 1, true, 11, now(), 1), (11, 'Own', 'own', 'SAFETY_GATE', 1, 1, false, 12, now(), 1), (12, 'Other', 'other', 'SAFETY_GATE', 2, 1, false, 13, now(), 1), (13, 'Different', 'different', 'INSPECTION_POINT', 1, 2, false, 14, now(), 1)");
    sql("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, required, sort_order, record_version, created_at, created_by) VALUES (100, 20, 'a', 'MERGE', true, 8, 15, now(), 1), (101, 20, 'b', 'REPLACE', false, 2, 16, now(), 1)");
    sql("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (101, 11, 7), (101, 10, 3)");
    factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of(
        "jakarta.persistence.nonJtaDataSource", source,
        "hibernate.hbm2ddl.auto", "validate",
        "hibernate.resource.beans.container", new TestBeanContainer()));
    em = factory.createEntityManager();
    em.getTransaction().begin();
    SecurityIdentity identity = mock(SecurityIdentity.class);
    user = em.find(User.class, 1L);
    user.getOrganization().getId();
    em.detach(user);
    when(identity.getRealUser()).thenReturn(user);
    ConfigurationAuthorization authorization = new ConfigurationAuthorization();
    inject(authorization, "identity", identity);
    service = new ConfigurationReadService();
    ConfigurationSetDao setDao = new ConfigurationSetDao();
    ConfigurationVersionDao versionDao = new ConfigurationVersionDao();
    RuleDao ruleDao = new RuleDao();
    inject(setDao, "em", em);
    inject(versionDao, "em", em);
    inject(ruleDao, "em", em);
    inject(service, "setDao", setDao);
    inject(service, "versionDao", versionDao);
    inject(service, "ruleDao", ruleDao);
    inject(service, "authorization", authorization);
  }

  @AfterEach
  void tearDown() throws Exception {
    if (em != null) {
      if (em.getTransaction().isActive()) em.getTransaction().rollback();
      em.close();
    }
    if (factory != null) factory.close();
    if (source != null && schema != null) sql("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
  }

  @Test
  void filtersAndTenantIsolationExecuteInPostgres() {
    assertEquals(List.of(1L, 2L), service.listSets().stream().map(s -> s.getId()).toList());
    assertEquals(List.of(10L, 11L, 13L), service.listRules(null, null, null, null).stream().map(r -> r.getId()).toList());
    assertEquals(List.of(10L), service.listRules("GLOBAL", null, 1L, "SAFETY_GATE").stream().map(r -> r.getId()).toList());
    assertEquals(List.of(11L), service.listRules("ORGANIZATION", 1L, 1L, "SAFETY_GATE").stream().map(r -> r.getId()).toList());
    assertEquals(List.of(13L), service.listRules("ORGANIZATION", null, 2L, "INSPECTION_POINT").stream().map(r -> r.getId()).toList());
    assertThrows(ForbiddenException.class, () -> service.listRules(null, 2L, null, null));
    assertThrows(BadRequestException.class, () -> service.listRules("GLOBAL", 1L, null, null));
    assertThrows(ForbiddenException.class, () -> service.getVersion(30L));
    assertEquals(List.of(10L), service.listVersions(1L).stream().map(v -> v.getId()).toList());
    user.setRoles(Set.of("administrator"));
    assertEquals(List.of(1L, 2L, 3L), service.listSets().stream().map(s -> s.getId()).toList());
    assertEquals(List.of(12L), service.listRules("ORGANIZATION", 2L, 1L, "SAFETY_GATE").stream().map(r -> r.getId()).toList());
    assertEquals(List.of(10L, 11L, 12L, 13L), service.listRules(null, null, null, null).stream().map(r -> r.getId()).toList());
    assertEquals(List.of(10L, 11L), service.listVersions(1L).stream().map(v -> v.getId()).toList());
    user.setRoles(Set.of());
    user.setOrganization(null);
    assertEquals(List.of(1L), service.listSets().stream().map(s -> s.getId()).toList());
    assertEquals(List.of(10L), service.listRules(null, null, null, null).stream().map(r -> r.getId()).toList());
    assertThrows(ForbiddenException.class, () -> service.getVersion(20L));
  }

  @Test
  void readsOrderedSectionsLinksAndTokensAndRejectsCrossTenantLink() throws Exception {
    assertEquals(3, service.listSets().get(1).getRecordVersion());
    var version = service.getVersion(20L);
    assertEquals(7, version.getRecordVersion());
    assertEquals(List.of(101L, 100L), version.getSections().stream().map(s -> s.getId()).toList());
    assertEquals(List.of(16, 15), version.getSections().stream().map(s -> s.getRecordVersion()).toList());
    var links = version.getSections().getFirst().getRules();
    assertEquals(List.of(3, 7), links.stream().map(l -> l.getSortOrder()).toList());
    assertEquals(List.of(10L, 11L), links.stream().map(l -> l.getRule().getId()).toList());
    assertEquals(List.of(11, 12), links.stream().map(l -> l.getRule().getRecordVersion()).toList());
    sql("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (101, 12, 9)");
    em.clear();
    assertThrows(ForbiddenException.class, () -> service.getVersion(20L));
    assertThrows(ForbiddenException.class, () -> service.listVersions(2L));
    user.setRoles(Set.of("administrator"));
    assertThrows(ForbiddenException.class, () -> service.getVersion(20L));
  }

  private void sql(String query) throws Exception {
    try (Connection connection = source.getConnection(); var statement = connection.createStatement()) {
      statement.execute(query);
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