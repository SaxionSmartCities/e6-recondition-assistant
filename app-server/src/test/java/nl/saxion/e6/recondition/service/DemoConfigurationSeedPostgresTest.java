package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import java.lang.reflect.Field;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.support.JsonNodeConverter;
import nl.saxion.e6.recondition.repository.ConfigSectionDefinitionDao;
import nl.saxion.e6.recondition.repository.ConfigSectionRuleDao;
import nl.saxion.e6.recondition.repository.ConfigurationSectionDao;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceFamilyDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.RiskCharacteristicDao;
import nl.saxion.e6.recondition.repository.RuleDao;
import org.flywaydb.core.Flyway;
import org.hibernate.resource.beans.container.spi.BeanContainer;
import org.hibernate.resource.beans.container.spi.ContainedBean;
import org.hibernate.resource.beans.spi.BeanInstanceProducer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

class DemoConfigurationSeedPostgresTest {
  private PostgresTestDatabase database;
  private EntityManagerFactory factory;
  private EntityManager em;
  private DemoConfigurationSeedService seedService;
  private ConfigurationSetDao configurationSetDao;

  @BeforeEach
  void setUp() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    database = new PostgresTestDatabase(url);
    var source = database.source();
    Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();

    factory =
        Persistence.createEntityManagerFactory(
            "migration-metadata",
            Map.of(
                "jakarta.persistence.nonJtaDataSource",
                source,
                "hibernate.hbm2ddl.auto",
                "validate",
                "hibernate.resource.beans.container",
                new TestBeanContainer()));
    em = factory.createEntityManager();

    seedService = new DemoConfigurationSeedService();
    inject(seedService, "log", mock(Logger.class));
    inject(seedService, "seedEnabled", true);

    configurationSetDao = dao(new ConfigurationSetDao());
    inject(seedService, "configurationSetDao", configurationSetDao);
    inject(seedService, "configurationVersionDao", dao(new ConfigurationVersionDao()));
    inject(seedService, "configurationSectionDao", dao(new ConfigurationSectionDao()));
    inject(seedService, "configSectionDefinitionDao", dao(new ConfigSectionDefinitionDao()));
    inject(seedService, "configSectionRuleDao", dao(new ConfigSectionRuleDao()));
    inject(seedService, "ruleDao", dao(new RuleDao()));
    inject(seedService, "deviceFamilyDao", dao(new DeviceFamilyDao()));
    inject(seedService, "deviceTypeDao", dao(new DeviceTypeDao()));
    inject(seedService, "riskCharacteristicDao", dao(new RiskCharacteristicDao()));
  }

  @AfterEach
  void tearDown() throws Exception {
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
  void seedsOrganizationConfigurationsOnFirstLoginAndIsIdempotent() throws Exception {
    // 1. Setup organization, supervisor, and operator in database
    long orgId = 888L;
    long supervisorId = 999L;
    long operatorId = 998L;
    try (Connection connection = database.source().getConnection();
        var statement = connection.createStatement()) {
      statement.execute(
          "INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) "
              + "VALUES (" + orgId + ", 'Recas', 'Reconditioning Assistant Service', 'recas.nl', 'managed-recas', 'ACTIVE', 0)");
      statement.execute(
          "INSERT INTO app_user(id, organization_id, email, issuer, subject, display_name, status) "
              + "VALUES (" + supervisorId + ", " + orgId + ", 'supervisor1@recas.nl', 'https://idm.data-ai-lab.nl/realms/recaf', 'sub-sup-1', 'Jon Super', 'ACTIVE')");
      statement.execute(
          "INSERT INTO user_role(user_id, role_name) VALUES (" + supervisorId + ", 'supervisor')");
      statement.execute(
          "INSERT INTO app_user(id, organization_id, email, issuer, subject, display_name, status) "
              + "VALUES (" + operatorId + ", " + orgId + ", 'operator1@recas.nl', 'https://idm.data-ai-lab.nl/realms/recaf', 'sub-op-1', 'Jon Operator', 'ACTIVE')");
      statement.execute(
          "INSERT INTO user_role(user_id, role_name) VALUES (" + operatorId + ", 'operator')");
    }

    User operator = em.find(User.class, operatorId);
    assertNotNull(operator);
    assertFalse(seedService.seedOrganizationIfNeeded(operator), "Operator first login must not trigger seed");
    assertFalse(configurationSetDao.hasConfigurationsForOrganization(orgId));

    User supervisor = em.find(User.class, supervisorId);
    assertNotNull(supervisor);
    assertEquals(orgId, supervisor.getOrganization().getId());

    // Initially organization has no configurations
    assertFalse(configurationSetDao.hasConfigurationsForOrganization(orgId));

    // 2. Perform seed with supervisor
    em.getTransaction().begin();
    boolean seeded = seedService.seedOrganizationIfNeeded(supervisor);
    em.getTransaction().commit();

    assertTrue(seeded, "Supervisor first login must seed organization");
    assertTrue(configurationSetDao.hasConfigurationsForOrganization(orgId));

    // 3. Verify seeded records in database
    em.clear();
    List<ConfigurationSet> sets =
        em.createQuery(
                "select s from ConfigurationSet s where s.organization.id = :orgId order by s.displayName",
                ConfigurationSet.class)
            .setParameter("orgId", orgId)
            .getResultList();

    assertEquals(2, sets.size());
    ConfigurationSet household = sets.get(0);
    assertEquals("Household vacuum cleaners", household.getDisplayName());
    assertNotNull(household.getDeviceFamily());
    assertEquals("Vacuum Cleaners", household.getDeviceFamily().getDisplayName());

    ConfigurationSet water = sets.get(1);
    assertEquals("Water vacuum cleaners", water.getDisplayName());
    assertNotNull(water.getDeviceType());
    assertEquals("Water vacuum cleaner", water.getDeviceType().getDisplayName());

    // Verify versions
    ConfigurationVersion householdVer =
        em.createQuery(
                "select v from ConfigurationVersion v where v.configurationSet.id = :setId",
                ConfigurationVersion.class)
            .setParameter("setId", household.getId())
            .getSingleResult();
    assertEquals(ConfigVersionStateType.PUBLISHED, householdVer.getStatus());
    assertEquals("1.0.0", householdVer.getSchemaVersion());
    long householdSectionsCount =
        em.createQuery(
                "select count(s) from ConfigurationSection s where s.configurationVersion.id = :verId",
                Long.class)
            .setParameter("verId", householdVer.getId())
            .getSingleResult();
    assertEquals(3, householdSectionsCount);

    ConfigurationVersion waterVer =
        em.createQuery(
                "select v from ConfigurationVersion v where v.configurationSet.id = :setId",
                ConfigurationVersion.class)
            .setParameter("setId", water.getId())
            .getSingleResult();
    assertEquals(ConfigVersionStateType.PUBLISHED, waterVer.getStatus());
    long waterSectionsCount =
        em.createQuery(
                "select count(s) from ConfigurationSection s where s.configurationVersion.id = :verId",
                Long.class)
            .setParameter("verId", waterVer.getId())
            .getSingleResult();
    assertEquals(2, waterSectionsCount);

    // 4. Second call must be idempotent and return false
    em.getTransaction().begin();
    boolean secondSeed = seedService.seedOrganizationIfNeeded(supervisor);
    em.getTransaction().commit();

    assertFalse(secondSeed, "Second call must not re-seed existing organization");
  }

  private <T> T dao(T dao) throws Exception {
    inject(dao, "em", em);
    return dao;
  }

  private static void inject(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }

  private static class TestBeanContainer implements BeanContainer {
    @Override
    public <B> ContainedBean<B> getBean(
        Class<B> type, LifecycleOptions options, BeanInstanceProducer producer) {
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
    public <B> ContainedBean<B> getBean(
        String name, Class<B> type, LifecycleOptions options, BeanInstanceProducer producer) {
      return getBean(type, options, producer);
    }

    @Override
    public void stop() {}
  }
}
