package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Persistence;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.ApplicabilityModeType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class PublishedAssignmentValidatorPostgresTest {
  @Test
  void impactUsesPersistedAssignmentsAndOrganizationContexts() throws Exception {
    run(em -> {
      var impact = new PublicationImpactService();
      impact.versions = inject(new ConfigurationVersionDao(), em);
      impact.types = inject(new DeviceTypeDao(), em);
      impact.organizations = inject(new OrganizationDao(), em);
      impact.authorization = mock(ConfigurationAuthorization.class);
      when(impact.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, null));
      var candidate = em.find(ConfigurationVersion.class, 3L);
      candidate.setApplicabilityMode(ApplicabilityModeType.ONLY_INCLUDED);
      em.flush();
      var report = impact.calculate(3L);
      assertEquals(2, report.changes().size());
      assertTrue(report.changes().stream().allMatch(PublicationImpactService.LayerChange::lost));
      assertEquals(List.of(new PublicationImpactService.Context(1L, 2L),
          new PublicationImpactService.Context(2L, 1L), new PublicationImpactService.Context(2L, 2L)),
          report.newlyUnavailable());
      assertEquals(nl.saxion.e6.recondition.domain.ConfigVersionStateType.DRAFT, candidate.getStatus());
    });
  }
  @Test
  void applicabilityModesAndGapsUsePersistedLists() throws Exception {
    run(em -> {
      var validator = validator(em);
      var candidate = em.find(ConfigurationVersion.class, 2L);
      var type = em.find(DeviceType.class, 1L);
      var other = em.find(DeviceType.class, 2L);
      em.find(ConfigurationVersion.class, 1L).getApplicabilityDeviceTypes().add(other);
      for (var mode : new ApplicabilityModeType[] {null, ApplicabilityModeType.ALL_EXCEPT,
          ApplicabilityModeType.ONLY_INCLUDED}) {
        candidate.setApplicabilityMode(mode);
        for (int listed : List.of(0, 1, 2)) {
          candidate.getApplicabilityDeviceTypes().clear();
          if (listed == 1) candidate.getApplicabilityDeviceTypes().add(type);
          if (listed == 2) candidate.getApplicabilityDeviceTypes().add(other);
          em.flush();
          boolean applies = mode == ApplicabilityModeType.ONLY_INCLUDED ? listed == 1 : listed != 1;
          if (applies) {
            var error = assertThrows(IllegalStateException.class, () -> validator.validateReplacement(candidate));
            assertTrue(error.getMessage().contains("[1, 2]"));
            assertTrue(error.getMessage().contains("device type 1"));
          } else {
            assertDoesNotThrow(() -> validator.validateReplacement(candidate));
          }
        }
      }
      // Neither family set applies to type 1: a gap is permitted.
      em.find(ConfigurationVersion.class, 1L).setApplicabilityMode(ApplicabilityModeType.ONLY_INCLUDED);
      candidate.setApplicabilityMode(ApplicabilityModeType.ONLY_INCLUDED);
      candidate.getApplicabilityDeviceTypes().clear();
      em.flush();
      assertDoesNotThrow(() -> validator.validateReplacement(candidate));
    });
  }

  @Test
  void replacementAndRemovalFirstTransferAreProspective() throws Exception {
    run(em -> {
      var validator = validator(em);
      var oldReplacement = em.find(ConfigurationVersion.class, 3L);
      var incoming = em.find(ConfigurationVersion.class, 2L);
      // Replacing set 1 must not count its old published version as another assignment.
      assertDoesNotThrow(() -> validator.validateReplacement(oldReplacement));
      assertThrows(IllegalStateException.class, () -> validator.validateReplacement(incoming));
      oldReplacement.setApplicabilityMode(ApplicabilityModeType.ONLY_INCLUDED);
      em.flush();
      assertDoesNotThrow(() -> validator.validateReplacement(oldReplacement));
      // Test-only publication simulation; production family publication remains blocked.
      em.createNativeQuery("UPDATE configuration_version SET status = 'RETIRED' WHERE id = 1").executeUpdate();
      em.createNativeQuery("UPDATE configuration_version SET status = 'PUBLISHED' WHERE id = 3").executeUpdate();
      em.clear();
      var transferred = em.find(ConfigurationVersion.class, 2L);
      assertDoesNotThrow(() -> validator.validateReplacement(transferred));
    });
  }

  @Test
  void membershipAndOverrideRemovalRespectIndependentLayersAndOrganizations() throws Exception {
    run(em -> {
      var validator = validator(em);
      var type = em.find(DeviceType.class, 1L);
      var target = em.find(DeviceFamily.class, 2L);
      assertDoesNotThrow(() -> validator.validateFamilyChange(type, target));
      // A second target-family set overlaps in organization 1, but a type override masks it.
      sql(em, "INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (9, 9, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1)");
      assertDoesNotThrow(() -> validator.validateFamilyChange(type, target));
      var unprotected = em.find(DeviceType.class, 2L);
      var membershipError = assertThrows(IllegalStateException.class,
          () -> validator.validateFamilyChange(unprotected, target));
      assertTrue(membershipError.getMessage().contains("[6, 9]"));
      assertEquals(1L, unprotected.getDeviceFamily().getId());
      var override = em.find(ConfigurationSet.class, 8L);
      // Removing the override in the current family is harmless; changing membership is hypothetical.
      assertDoesNotThrow(() -> validator.validateOverrideRemoval(override));
      assertEquals(1L, type.getDeviceFamily().getId());
      sql(em, "UPDATE device_type SET device_family = 2 WHERE id = 1");
      em.clear();
      var removed = em.find(ConfigurationSet.class, 8L);
      var error = assertThrows(IllegalStateException.class, () -> validator.validateOverrideRemoval(removed));
      assertTrue(error.getMessage().contains("organization 1"));
      assertTrue(error.getMessage().contains("[6, 9]"));
      // An override in organization 1 does not hide a conflict in organization 2.
      sql(em, "INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (10, 10, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1)");
      var moved = em.find(DeviceType.class, 1L);
      var conflict = assertThrows(IllegalStateException.class, () -> validator.validateFamilyChange(moved, target));
      assertTrue(conflict.getMessage().contains("organization 2"));
      assertTrue(conflict.getMessage().contains("[7, 10]"));
    });
  }

  private static void run(CheckedConsumer work) throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      var source = database.source();
      Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
      database.clearSeedData();
      try (var connection = source.getConnection(); var s = connection.createStatement()) {
        s.execute("INSERT INTO device_family(id, standard) VALUES (1, true), (2, true)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (1, 1), (2, 1), (3, 2)");
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'org1', 'Org 1', 'org1.test', 'org1', 'ACTIVE', 0), (2, 'org2', 'Org 2', 'org2.test', 'org2', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE')");
        s.execute("INSERT INTO configuration_set(id, device_family_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (1, 1, 'GLOBAL', null, 'one', now(), 1), (2, 1, 'GLOBAL', null, 'two', now(), 1), (6, 2, 'ORGANIZATION', 1, 'six', now(), 1), (7, 2, 'ORGANIZATION', 2, 'seven', now(), 1), (9, 2, 'ORGANIZATION', 1, 'nine', now(), 1), (10, 2, 'ORGANIZATION', 2, 'ten', now(), 1)");
        s.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (8, 1, 'ORGANIZATION', 1, 'override', now(), 1)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1), (2, 2, 1, 'DRAFT', 0, '1.0.0', false, false, now(), 1), (3, 1, 2, 'DRAFT', 0, '1.0.0', false, false, now(), 1), (6, 6, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1), (7, 7, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1), (8, 8, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        var em = factory.createEntityManager();
        try {
          em.getTransaction().begin();
          inject(new ConfigurationVersionDao(), em).lockPublicationGate();
          work.accept(em);
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
    }
  }

  private static PublishedAssignmentValidator validator(EntityManager em) throws Exception {
    var validator = new PublishedAssignmentValidator();
    validator.versions = inject(new ConfigurationVersionDao(), em);
    validator.types = inject(new DeviceTypeDao(), em);
    return validator;
  }

  private static <T> T inject(T dao, EntityManager em) throws Exception {
    var field = dao.getClass().getDeclaredField("em");
    field.setAccessible(true);
    field.set(dao, em);
    return dao;
  }

  private static void sql(EntityManager em, String sql) {
    em.createNativeQuery(sql).executeUpdate();
  }

  @FunctionalInterface
  private interface CheckedConsumer {
    void accept(EntityManager em) throws Exception;
  }
}