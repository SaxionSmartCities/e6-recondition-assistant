package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.enterprise.inject.Produces;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Persistence;
import jakarta.transaction.Transactional;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.mapping.DeviceTypeMapper;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.ConfigurationAuthorization;
import nl.saxion.e6.recondition.service.DeviceService;
import nl.saxion.e6.recondition.service.WorkflowSnapshotResolver;
import org.flywaydb.core.Flyway;
import org.jboss.weld.environment.se.Weld;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

/** Weld SE interceptor with resource-local PostgreSQL JPA; not a WildFly JTA test. */
class DeviceTypePreviewPostgresTest {
  @ApplicationScoped
  public static class Dependencies {
    @Produces static EntityManager em;
    @Produces static SecurityIdentity identity;
    @Produces static ObjectMapper mapper = new ObjectMapper();
    @Produces static Logger logger = mock(Logger.class);
    @Produces static OrganizationDao organizations = mock(OrganizationDao.class);
    @Produces static DeviceService devices = mock(DeviceService.class);
    @Produces static DeviceTypeMapper deviceMapper = mock(DeviceTypeMapper.class);
  }

  // Weld SE does not provide the application server's JTA interceptor or managed persistence context.
  @Interceptor
  @Transactional
  @Priority(Interceptor.Priority.PLATFORM_BEFORE + 200)
  public static class LocalTransactionInterceptor {
    static int commits;
    @AroundInvoke
    public Object invoke(InvocationContext context) throws Exception {
      var transaction = Dependencies.em.getTransaction();
      boolean owner = !transaction.isActive();
      if (owner) transaction.begin();
      try {
        var result = context.proceed();
        if (owner) {
          transaction.commit();
          commits++;
        }
        return result;
      } catch (Exception e) {
        if (owner && transaction.isActive()) transaction.rollback();
        throw e;
      }
    }
  }

  @ApplicationScoped
  public static class Caller {
    @jakarta.inject.Inject DeviceTypesResource resource;
    @ActivateRequestContext
    public DeviceTypesResource.PreviewSnapshotResponse preview() {
      var response = resource.createPreviewSnapshot(1L);
      assertEquals(200, response.getStatus(), () -> mockingDetails(Dependencies.logger).getInvocations().toString());
      return (DeviceTypesResource.PreviewSnapshotResponse) response.getEntity();
    }
  }

  @Test
  void previewCommitsSnapshotWithoutChangingOtherRecords() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      var source = database.source();
      Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
      database.clearSeedData();
      try (var connection = source.getConnection(); var s = connection.createStatement()) {
        s.execute("INSERT INTO device_family(id) VALUES (1)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (1, 1)");
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE')");
        s.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, display_name, created_at, created_by) VALUES (1, 1, 'GLOBAL', 'test', now(), 1)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1)");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (1, 'Check', 'check', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 1, true)");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (1, 1, 'check', 'MERGE', 1, 0, now(), 1)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (1, 1, 1)");
        s.execute("INSERT INTO device(id, organization_id, identifier, device_type_id) VALUES (1, 1, 'existing-device', 1)");
        s.execute("INSERT INTO configuration_payload(id, payload, schema_version, checksum, record_version, created_at, created_by) VALUES (987651, '{}', '1', 'existing-payload', 0, now(), 1)");
        s.execute("INSERT INTO job(id, organization_id, device_id, operator_id, configuration_payload_id, status, cursor, action_revision, created_at) VALUES ('00000000-0000-0000-0000-000000000001', 1, 1, 1, 987651, 'IN_PROGRESS', 'legacy', 3, now())");
      }
      var before = contents(source);
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
          var em = factory.createEntityManager()) {
        Dependencies.em = em;
        var org = em.find(Organization.class, 1L);
        var user = new User();
        user.setId(1L);
        user.setOrganization(org);
        user.setStatus(UserStatusType.ACTIVE);
        user.setRoles(Set.of("SUPERVISOR"));
        Dependencies.identity = mock(SecurityIdentity.class);
        when(Dependencies.identity.getRealUser()).thenReturn(user);
        LocalTransactionInterceptor.commits = 0;
        try (var container = new Weld().disableDiscovery().addBeanClasses(Dependencies.class,
            LocalTransactionInterceptor.class, Caller.class, DeviceTypesResource.class,
            DeviceTypeDao.class, ConfigurationVersionDao.class, ConfigurationPayloadDao.class,
            ConfigurationAuthorization.class, WorkflowSnapshotResolver.class).initialize()) {
          var caller = container.select(Caller.class).get();
          var first = caller.preview();
          var second = caller.preview();
          assertEquals(2, LocalTransactionInterceptor.commits);
          assertTrue(first.preview());
          assertEquals(first.snapshotId(), second.snapshotId());
          assertEquals("1", first.snapshot().global().versionId());
          assertEquals("workflow-snapshot/1", first.schemaVersion());
          try (var connection = source.getConnection(); var query = connection.prepareStatement(
              "select payload, schema_version, checksum from configuration_payload where id = ?")) {
            query.setLong(1, first.snapshotId());
            try (var rows = query.executeQuery()) {
              assertTrue(rows.next(), "interceptor must commit before resource returns");
              assertEquals(first.snapshot(), Dependencies.mapper.readValue(rows.getString(1),
                  nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.class));
              assertEquals(first.schemaVersion(), rows.getString(2));
              assertEquals(first.checksum(), rows.getString(3));
              assertFalse(rows.next());
            }
          }
        }
      }
      assertEquals(before, contents(source), "existing table rows must be unchanged");
      try (var connection = source.getConnection(); var s = connection.createStatement();
          var rows = s.executeQuery("select count(*) from configuration_payload")) {
        assertTrue(rows.next());
        assertEquals(2, rows.getLong(1));
      }
    }
  }

  private static Map<String, String> contents(javax.sql.DataSource source) throws Exception {
    var result = new TreeMap<String, String>();
    try (var connection = source.getConnection(); var tables = connection.createStatement();
        var rows = tables.executeQuery("select tablename from pg_tables where schemaname = 'public'")) {
      while (rows.next()) {
        String table = rows.getString(1);
        try (var query = connection.createStatement(); var data = query.executeQuery(
            "select coalesce(string_agg(row_to_json(t)::text, E'\\n' order by row_to_json(t)::text), '') from \"" + table.replace("\"", "\"\"") + "\" t"
                + (table.equals("configuration_payload") ? " where id = 987651" : ""))) {
          data.next();
          result.put(table, data.getString(1));
        }
      }
    }
    return result;
  }
}
