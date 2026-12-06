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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.ConfigurationSectionDao;
import nl.saxion.e6.recondition.repository.ConfigSectionDefinitionDao;
import nl.saxion.e6.recondition.repository.ConfigSectionRuleDao;
import nl.saxion.e6.recondition.repository.RuleDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.dto.SectionWriteRequest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/** Real PostgreSQL repositories and caller-managed transactions, without CDI interception. */
class WorkflowSnapshotResolverPostgresTest {
  enum Mutation { CREATE, EDIT, PUBLISH }

  @Test
  void candidateQueriesFilterFamilyApplicabilityForPublishedAndDrafts() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      var source = database.source();
      Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
      database.clearSeedData();
      try (var connection = source.getConnection(); var s = connection.createStatement()) {
        s.execute("INSERT INTO device_family(id) VALUES (1), (2)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (1, 1), (2, 1), (3, 2)");
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE')");
        s.execute("INSERT INTO configuration_set(id, device_family_id, scope_type, display_name, created_at, created_by) VALUES (1, 1, 'GLOBAL', 'family', now(), 1)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1), (2, 1, 2, 'DRAFT', 0, '1.0.0', false, false, now(), 1)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        var em = factory.createEntityManager();
        try {
          em.getTransaction().begin();
          var dao = inject(new ConfigurationVersionDao(), "em", em);
          dao.lockPublicationGate();
          var type = em.find(DeviceType.class, 1L);
          var otherFamily = em.find(DeviceType.class, 3L);
          var published = em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, 1L);
          var draft = em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, 2L);
          var other = em.find(DeviceType.class, 2L);
          for (var mode : new nl.saxion.e6.recondition.domain.ApplicabilityModeType[] {null,
              nl.saxion.e6.recondition.domain.ApplicabilityModeType.ALL_EXCEPT,
              nl.saxion.e6.recondition.domain.ApplicabilityModeType.ONLY_INCLUDED}) {
            published.setApplicabilityMode(mode);
            draft.setApplicabilityMode(mode);
            for (int listed : List.of(0, 1, 2)) {
              published.getApplicabilityDeviceTypes().clear();
              draft.getApplicabilityDeviceTypes().clear();
              if (listed == 1) { published.getApplicabilityDeviceTypes().add(type); draft.getApplicabilityDeviceTypes().add(type); }
              if (listed == 2) { published.getApplicabilityDeviceTypes().add(other); draft.getApplicabilityDeviceTypes().add(other); }
              em.flush();
              boolean expected = mode == nl.saxion.e6.recondition.domain.ApplicabilityModeType.ONLY_INCLUDED
                  ? listed == 1 : listed != 1;
              assertEquals(expected, !dao.findPublished(type, null, ConfigSetScopeType.GLOBAL).isEmpty(), mode + " published " + listed);
              assertEquals(List.of(2L), dao.findDrafts(type, null, ConfigSetScopeType.GLOBAL).stream().map(v -> v.getId()).toList(), mode + " draft " + listed);
              assertTrue(dao.findPublished(otherFamily, null, ConfigSetScopeType.GLOBAL).isEmpty());
              assertTrue(dao.findDrafts(otherFamily, null, ConfigSetScopeType.GLOBAL).isEmpty());
            }
          }
          published.setApplicabilityMode(nl.saxion.e6.recondition.domain.ApplicabilityModeType.ONLY_INCLUDED);
          published.getApplicabilityDeviceTypes().clear();
          em.flush();
          var resolver = new WorkflowSnapshotResolver();
          resolver.versions = dao;
          var org = em.find(Organization.class, 1L);
          assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.resolve(type, org));

          published.setApplicabilityMode(nl.saxion.e6.recondition.domain.ApplicabilityModeType.ALL_EXCEPT);
          draft.setApplicabilityMode(nl.saxion.e6.recondition.domain.ApplicabilityModeType.ALL_EXCEPT);
          draft.getApplicabilityDeviceTypes().clear();
          draft.getApplicabilityDeviceTypes().add(type);
          em.flush();
          resolver.authorization = mock(ConfigurationAuthorization.class);
          when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, 1L));
          assertEquals(List.of(1L), dao.findPublished(type, null, ConfigSetScopeType.GLOBAL).stream().map(v -> v.getId()).toList());
          assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.preview(type, org));

          em.createNativeQuery("INSERT INTO configuration_set(id, device_family_id, scope_type, display_name, created_at, created_by) VALUES (9, 1, 'GLOBAL', 'overlap', now(), 1)").executeUpdate();
          em.createNativeQuery("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (9, 9, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1)").executeUpdate();
          var ambiguity = assertThrows(IllegalStateException.class, () -> resolver.resolve(type, org));
          assertTrue(ambiguity.getMessage().contains("[1, 9]"));
          em.createNativeQuery("DELETE FROM configuration_version WHERE id = 9").executeUpdate();
          em.createNativeQuery("DELETE FROM configuration_set WHERE id = 9").executeUpdate();
          published.setApplicabilityMode(nl.saxion.e6.recondition.domain.ApplicabilityModeType.ONLY_INCLUDED);
          em.flush();

          em.createNativeQuery("INSERT INTO configuration_set(id, device_type_id, scope_type, display_name, created_at, created_by) VALUES (2, 1, 'GLOBAL', 'type', now(), 1)").executeUpdate();
          em.createNativeQuery("INSERT INTO configuration_set(id, device_family_id, organization_id, scope_type, display_name, created_at, created_by) VALUES (3, 1, 1, 'ORGANIZATION', 'org family', now(), 1)").executeUpdate();
          em.createNativeQuery("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (3, 2, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1), (4, 3, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1)").executeUpdate();
          em.createNativeQuery("UPDATE configuration_version SET applicability_mode = 'ONLY_INCLUDED' WHERE id = 4").executeUpdate();
          em.createNativeQuery("INSERT INTO configuration_version_device_type(configuration_version_id, device_type_id) VALUES (4, 1)").executeUpdate();
          assertEquals(List.of(3L), dao.findPublished(type, null, ConfigSetScopeType.GLOBAL).stream().map(v -> v.getId()).toList());
          assertEquals(List.of(4L), dao.findPublished(type, org, ConfigSetScopeType.ORGANIZATION).stream().map(v -> v.getId()).toList());
          assertTrue(dao.findPublished(other, org, ConfigSetScopeType.ORGANIZATION).isEmpty());
          assertTrue(dao.findPublished(type, null, ConfigSetScopeType.ORGANIZATION).isEmpty());
          em.getTransaction().rollback();
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
    }
  }

  @Test
  void previewSerializesWithAuthoringAndRollback() throws Exception {
    for (var mutation : Mutation.values()) {
      for (boolean writerFirst : List.of(true, false)) {
        for (boolean rollback : List.of(true, false)) {
          exercisePreview(mutation, writerFirst, rollback);
        }
      }
    }
  }

  private void exercisePreview(Mutation mutation, boolean writerFirst, boolean rollback) throws Exception {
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
        if (mutation != Mutation.CREATE) s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (2, 1, 2, 'DRAFT', 0, '1.0.0', false, false, now(), 1)");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (1, 'Old', 'old', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 1, true), (2, 'New', 'new', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 1, true)");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (1, 1, 'check', 'MERGE', 1, 0, now(), 1)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (1, 1, 1)");
        if (mutation != Mutation.CREATE) {
          s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (2, 2, 'check', 'MERGE', 1, 0, now(), 1)");
          s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (2, 1, 1)");
        }
        s.execute("SELECT setval(pg_get_serial_sequence('configuration_version', 'id'), 10)");
        s.execute("SELECT setval(pg_get_serial_sequence('configuration_section', 'id'), 10)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
          var executor = Executors.newSingleThreadExecutor()) {
        var first = factory.createEntityManager();
        try (var cdi = auditCdi(first)) {
          first.getTransaction().begin();
          long firstPayload = writerFirst ? mutate(first, mutation) : preview(first);
          String firstPinned = writerFirst ? null : (String) first.createNativeQuery(
              "select payload from configuration_payload where id = :id")
              .setParameter("id", firstPayload).getSingleResult();
          int firstPid = pid(first);
          var waitingPid = new CompletableFuture<Integer>();
          var waiting = executor.submit(() -> {
            var second = factory.createEntityManager();
            try (var secondCdi = auditCdi(second)) {
              second.getTransaction().begin();
              waitingPid.complete(pid(second));
              long result = writerFirst ? preview(second) : mutate(second, mutation);
              second.getTransaction().commit();
              return result;
            } finally {
              if (second.getTransaction().isActive()) second.getTransaction().rollback();
              second.close();
            }
          });
          try {
            assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), firstPid);
            assertFalse(waiting.isDone());
          } finally {
            if (rollback) first.getTransaction().rollback();
            else first.getTransaction().commit();
          }
          long secondResult = waiting.get(10, TimeUnit.SECONDS);
          long observed = writerFirst ? secondResult : firstPayload;
          long draftId = mutation == Mutation.CREATE ? (writerFirst ? firstPayload : secondResult) : 2;
          String beforeVersion = mutation == Mutation.CREATE ? "1" : "2";
          String afterVersion = mutation == Mutation.CREATE ? Long.toString(draftId) : "2";
          String beforeStatus = mutation == Mutation.CREATE ? "PUBLISHED" : "DRAFT";
          String afterStatus = mutation == Mutation.PUBLISH ? "PUBLISHED" : "DRAFT";
          boolean observedAfter = writerFirst && !rollback;
          String pinned = null;
          if (writerFirst || !rollback) {
            verifyPreview(source, observed, observedAfter ? afterVersion : beforeVersion,
                observedAfter && mutation == Mutation.EDIT ? "new" : "old",
                observedAfter ? afterStatus : beforeStatus);
            pinned = writerFirst ? payload(source, observed) : firstPinned;
          } else {
            assertPayloadAbsent(source, observed);
          }
          first.clear();
          first.getTransaction().begin();
          long after = preview(first);
          first.getTransaction().commit();
          boolean mutationCommitted = !writerFirst || !rollback;
          verifyPreview(source, after, mutationCommitted ? afterVersion : beforeVersion,
              mutationCommitted && mutation == Mutation.EDIT ? "new" : "old",
              mutationCommitted ? afterStatus : beforeStatus);
          if (writerFirst || !rollback) {
            assertEquals(pinned, payload(source, observed));
            verifyPreview(source, observed, observedAfter ? afterVersion : beforeVersion,
                observedAfter && mutation == Mutation.EDIT ? "new" : "old",
                observedAfter ? afterStatus : beforeStatus);
          }
        } finally {
          if (first.getTransaction().isActive()) first.getTransaction().rollback();
          first.close();
        }
      }
    }
  }

  private static org.mockito.MockedStatic<CDI> auditCdi(EntityManager em) {
    var identity = identity(em);
    CDI<Object> container = mock(CDI.class);
    Instance<SecurityIdentity> identities = mock(Instance.class);
    when(identities.isResolvable()).thenReturn(true);
    when(identities.get()).thenReturn(identity);
    doReturn(identities).when(container).select(SecurityIdentity.class);
    var cdi = mockStatic(CDI.class);
    cdi.when(CDI::current).thenReturn(container);
    return cdi;
  }

  private static SecurityIdentity identity(EntityManager em) {
    var user = em.find(User.class, 1L);
    user.setRoles(Set.of("ADMINISTRATOR"));
    var identity = mock(SecurityIdentity.class);
    when(identity.getRealUser()).thenReturn(user);
    return identity;
  }

  private static long preview(EntityManager em) throws Exception {
    var identity = identity(em);
    var resolver = new WorkflowSnapshotResolver();
    resolver.versions = inject(new ConfigurationVersionDao(), "em", em);
    resolver.payloads = inject(inject(new ConfigurationPayloadDao(), "em", em), "identity", identity);
    resolver.authorization = inject(new ConfigurationAuthorization(), "identity", identity);
    resolver.objectMapper = new ObjectMapper();
    return resolver.previewAndPersist(em.find(DeviceType.class, 1L), em.find(Organization.class, 1L)).getId();
  }

  private static long mutate(EntityManager em, Mutation mutation) throws Exception {
    var service = new ConfigurationWriteService();
    inject(service, "sets", inject(new ConfigurationSetDao(), "em", em));
    inject(service, "versions", inject(new ConfigurationVersionDao(), "em", em));
    var validator = new PublishedAssignmentValidator();
    validator.versions = inject(new ConfigurationVersionDao(), "em", em);
    validator.types = inject(new nl.saxion.e6.recondition.repository.DeviceTypeDao(), "em", em);
    inject(service, "assignmentValidator", validator);
    inject(service, "sections", inject(new ConfigurationSectionDao(), "em", em));
    inject(service, "definitions", inject(new ConfigSectionDefinitionDao(), "em", em));
    inject(service, "links", inject(new ConfigSectionRuleDao(), "em", em));
    inject(service, "ruleDao", inject(new RuleDao(), "em", em));
    var authorization = inject(new ConfigurationAuthorization(), "identity", identity(em));
    inject(service, "authorization", authorization);
    var impact = impact(em, authorization);
    inject(service, "publicationImpact", impact);
    return switch (mutation) {
      case CREATE -> service.createDraft(1L, 1L).id();
      case EDIT -> {
        service.updateSection(2L, 2L, new SectionWriteRequest("check", OverrideModeType.MERGE, true, 1, List.of(2L), 0));
        yield 2L;
      }
      case PUBLISH -> {
        var report = impact.calculate(2L);
        service.publish(1L, 2L, report.candidateRevision(), report.fingerprint(), true);
        yield 2L;
      }
    };
  }

  private static void verifyPreview(DataSource source, long id, String version, String rule, String status) throws Exception {
    try (var connection = source.getConnection(); var statement = connection.prepareStatement("select payload from configuration_payload where id = ?")) {
      statement.setLong(1, id);
      try (var rows = statement.executeQuery()) {
        assertTrue(rows.next(), "preview must be committed");
        var json = new ObjectMapper().readTree(rows.getString(1));
        var global = json.path("global");
        var content = new ObjectMapper().readTree(global.path("content").asText());
        assertEquals(version, global.path("versionId").asText());
        assertEquals(version, content.path("id").asText());
        assertEquals(status, content.path("status").asText());
        assertEquals(rule, content.path("sections").get(0).path("rules").get(0).path("key").asText());
        assertEquals(rule, json.path("sections").get(0).path("rules").get(0).path("ruleId").asText());
        assertTrue(json.path("organization").isNull());
      }
    }
  }

  private static void assertPayloadAbsent(DataSource source, long id) throws Exception {
    try (var connection = source.getConnection(); var statement = connection.prepareStatement("select 1 from configuration_payload where id = ?")) {
      statement.setLong(1, id);
      try (var rows = statement.executeQuery()) { assertFalse(rows.next()); }
    }
  }

  private static String payload(DataSource source, long id) throws Exception {
    try (var connection = source.getConnection(); var statement = connection.prepareStatement("select payload from configuration_payload where id = ?")) {
      statement.setLong(1, id);
      try (var rows = statement.executeQuery()) {
        assertTrue(rows.next());
        return rows.getString(1);
      }
    }
  }
  @Test
  void resolvesAndPersistsOrganizationOnlyWithRealSelectionAndValidation() throws Exception {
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
      }
      try (var factory = Persistence.createEntityManagerFactory(
          "migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        var em = factory.createEntityManager();
        try {
          em.getTransaction().begin();
          assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> snapshot(em));
          em.getTransaction().rollback();
          try (var connection = source.getConnection(); var s = connection.createStatement()) {
            s.execute("INSERT INTO configuration_set(id, device_family_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (1, 1, 'ORGANIZATION', 1, 'family', now(), 1)");
            s.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (2, 1, 'ORGANIZATION', 1, 'type', now(), 1)");
            s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, published_at, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, false, false, '2025-02-01', now(), 1), (2, 2, 1, 'DRAFT', 0, false, false, '2025-01-01', now(), 1)");
            s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1)");
            s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (1, 'Check', 'check', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 1, true)");
            s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (1, 1, 'check', 'REPLACE', 1, 0, now(), 1), (2, 2, 'check', 'REPLACE', 1, 0, now(), 1)");
            s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (1, 1, 1), (2, 1, 1)");
            s.execute("INSERT INTO media_asset(id, media_type, storage_uri) VALUES (1, 'IMAGE', 'test')");
          }
          em.clear();
          em.getTransaction().begin();
          long familyPayload = snapshot(em);
          em.getTransaction().commit();
          assertOrganizationPayload(source, familyPayload, "1");
          try (var connection = source.getConnection(); var s = connection.createStatement()) {
            s.execute("UPDATE configuration_version SET status = 'PUBLISHED' WHERE id = 2");
          }
          em.clear();
          em.getTransaction().begin();
          long typePayload = snapshot(em);
          em.getTransaction().commit();
          assertOrganizationPayload(source, typePayload, "2");
          assertOrganizationPayload(source, familyPayload, "1");
          for (String mode : List.of("INHERIT", "MERGE", "APPEND")) {
            try (var connection = source.getConnection(); var s = connection.createStatement()) {
              s.execute("UPDATE configuration_section SET override_mode = '" + mode + "' WHERE id = 2");
            }
            em.clear();
            em.getTransaction().begin();
            assertThrows(IllegalArgumentException.class, () -> snapshot(em));
            em.getTransaction().rollback();
          }
          try (var connection = source.getConnection(); var s = connection.createStatement()) {
            s.execute("UPDATE configuration_section SET override_mode = 'REPLACE' WHERE id = 2");
          }
          for (String change : List.of(
              "UPDATE configuration_version SET final_photo_required = true WHERE id = 2",
              "UPDATE rule SET photo_required = 'ON_UNACCEPTABLE_OUTCOME' WHERE id = 1",
              "INSERT INTO configuration_media_reference(configuration_version_id, media_asset_id, section_definition, usage_role) VALUES (2, 1, 'check', 'REFERENCE')")) {
            try (var connection = source.getConnection(); var s = connection.createStatement()) {
              s.execute(change);
            }
            em.clear();
            em.getTransaction().begin();
            assertThrows(IllegalArgumentException.class, () -> snapshot(em));
            em.getTransaction().rollback();
            try (var connection = source.getConnection(); var s = connection.createStatement()) {
              s.execute("UPDATE configuration_version SET final_photo_required = false WHERE id = 2");
              s.execute("UPDATE rule SET photo_required = 'NO' WHERE id = 1");
              s.execute("DELETE FROM configuration_media_reference WHERE configuration_version_id = 2");
            }
          }
          assertOrganizationPayload(source, typePayload, "2");
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
    }
  }

  private static void assertOrganizationPayload(DataSource source, long id, String version) throws Exception {
    try (var connection = source.getConnection();
        var statement = connection.prepareStatement("select payload, schema_version from configuration_payload where id = ?")) {
      statement.setLong(1, id);
      try (var rows = statement.executeQuery()) {
        assertTrue(rows.next());
        var json = new ObjectMapper().readTree(rows.getString(1));
        assertEquals("workflow-snapshot/1", rows.getString(2));
        assertTrue(json.path("global").isNull());
        assertEquals(version, json.path("organization").path("versionId").asText());
        assertEquals(version, new ObjectMapper().readTree(json.path("organization").path("content").asText()).path("id").asText());
        assertEquals("check", json.path("sections").get(0).path("rules").get(0).path("ruleId").asText());
      }
    }
  }

  @Test
  void rejectsLinkedMediaInSelectedSourcesBeforePersisting() throws Exception {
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
        s.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (1, 1, 'GLOBAL', null, 'global', now(), 1), (2, 1, 'ORGANIZATION', 1, 'org', now(), 1)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, false, false, now(), 1), (2, 2, 1, 'PUBLISHED', 0, false, false, now(), 1), (3, 1, 2, 'DRAFT', 0, false, false, now(), 1)");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1), ('unused', 'Unused', 'SAFETY_CHECK', 0, now(), 1)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by) VALUES (1, 'Base', 'base', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 1), (2, 'Override', 'override', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 1), (3, 'Unrelated', 'unrelated', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 1)");
        s.execute("UPDATE rule SET global = true");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (1, 1, 'check', 'MERGE', 1, 0, now(), 1), (2, 2, 'check', 'REPLACE', 1, 0, now(), 1)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (1, 1, 1), (2, 2, 1)");
        s.execute("INSERT INTO media_asset(id, media_type, storage_uri) VALUES (1, 'IMAGE', 'test')");
        s.execute("INSERT INTO configuration_media_reference(configuration_version_id, media_asset_id, section_definition, usage_role) VALUES (3, 1, 'unused', 'REFERENCE')");
        s.execute("INSERT INTO rule_media_reference(rule_id, media_asset_id, usage_role) VALUES (3, 1, 'REFERENCE')");
      }
      try (EntityManagerFactory factory = Persistence.createEntityManagerFactory(
          "migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
        EntityManager em = factory.createEntityManager();
        try {
          em.getTransaction().begin();
          long payload = snapshot(em);
          em.getTransaction().commit();
          assertTrue(payload > 0);
          for (String link : List.of(
              "INSERT INTO configuration_media_reference(configuration_version_id, media_asset_id, section_definition, usage_role) VALUES (1, 1, 'unused', 'REFERENCE')",
              "INSERT INTO configuration_media_reference(configuration_version_id, media_asset_id, section_definition, rule_id, usage_role) VALUES (2, 1, 'check', 2, 'INSTRUCTION')",
              "INSERT INTO rule_media_reference(rule_id, media_asset_id, usage_role) VALUES (1, 1, 'INSTRUCTION')",
              "INSERT INTO rule_media_reference(rule_id, media_asset_id, usage_role) VALUES (2, 1, 'REFERENCE')")) {
            try (var connection = source.getConnection(); var s = connection.createStatement()) {
              s.execute(link);
            }
            em.clear();
            em.getTransaction().begin();
            var failure = assertThrows(IllegalArgumentException.class, () -> snapshot(em));
            assertTrue(failure.getMessage().contains("media"));
            em.getTransaction().rollback();
            try (var connection = source.getConnection(); var s = connection.createStatement()) {
              s.execute("DELETE FROM configuration_media_reference WHERE configuration_version_id IN (1, 2)");
              s.execute("DELETE FROM rule_media_reference WHERE rule_id IN (1, 2)");
              try (var rows = s.executeQuery("SELECT count(*) FROM configuration_payload")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1));
              }
            }
          }
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
    }
  }
  @Test
  void publicationBeforeSnapshot() throws Exception {
    exercise(true);
  }

  @Test
  void snapshotBeforePublication() throws Exception {
    exercise(false);
  }

  private void exercise(boolean publisherFirst) throws Exception {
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
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, false, false, now(), 1), (2, 1, 2, 'DRAFT', 0, false, false, now(), 1)");
        s.execute("UPDATE configuration_version SET schema_version = '1.0.0'");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by) VALUES (1, 'Old', 'old', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 1), (2, 'New', 'new', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 1)");
        s.execute("UPDATE rule SET global = true");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (1, 1, 'check', 'MERGE', 1, 0, now(), 1), (2, 2, 'check', 'MERGE', 1, 0, now(), 1)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (1, 1, 1), (2, 2, 1)");
      }
      try (EntityManagerFactory factory = Persistence.createEntityManagerFactory(
              "migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
          var executor = Executors.newSingleThreadExecutor()) {
        EntityManager first = factory.createEntityManager();
        try {
          first.getTransaction().begin();
          long firstPayload = 0;
          if (publisherFirst) {
            publish(first);
          } else {
            firstPayload = snapshot(first);
          }
          int firstPid = pid(first);
          var waitingPid = new CompletableFuture<Integer>();
          var waiting = executor.submit(() -> {
            EntityManager second = factory.createEntityManager();
            try {
              second.getTransaction().begin();
              waitingPid.complete(pid(second));
              long id;
              if (publisherFirst) {
                id = snapshot(second);
              } else {
                publish(second);
                id = 0;
              }
              second.getTransaction().commit();
              return id;
            } finally {
              if (second.getTransaction().isActive()) second.getTransaction().rollback();
              second.close();
            }
          });
          try {
            assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), firstPid);
            assertFalse(waiting.isDone());
          } finally {
            first.getTransaction().commit();
          }
          long secondPayload = waiting.get(10, TimeUnit.SECONDS);
          verifyPayload(source, publisherFirst ? secondPayload : firstPayload,
              publisherFirst ? "2" : "1", publisherFirst ? "new" : "old");
          if (!publisherFirst) {
            first.clear();
            first.getTransaction().begin();
            long after = snapshot(first);
            first.getTransaction().commit();
            assertNotEquals(firstPayload, after);
            verifyPayload(source, after, "2", "new");
            verifyPayload(source, firstPayload, "1", "old");
          }
        } finally {
          if (first.getTransaction().isActive()) first.getTransaction().rollback();
          first.close();
        }
      }
    }
  }

  private static void publish(EntityManager em) throws Exception {
    var user = new User();
    user.setStatus(UserStatusType.ACTIVE);
    user.setRoles(Set.of("ADMINISTRATOR"));
    var identity = mock(SecurityIdentity.class);
    when(identity.getRealUser()).thenReturn(user);
    var authorization = inject(new ConfigurationAuthorization(), "identity", identity);
    var service = new ConfigurationWriteService();
    inject(service, "sets", inject(new ConfigurationSetDao(), "em", em));
    inject(service, "versions", inject(new ConfigurationVersionDao(), "em", em));
    var validator = new PublishedAssignmentValidator();
    validator.versions = inject(new ConfigurationVersionDao(), "em", em);
    validator.types = inject(new nl.saxion.e6.recondition.repository.DeviceTypeDao(), "em", em);
    inject(service, "assignmentValidator", validator);
    inject(service, "authorization", authorization);
    var impact = impact(em, authorization);
    inject(service, "publicationImpact", impact);
    var report = impact.calculate(2L);
    service.publish(1L, 2L, report.candidateRevision(), report.fingerprint(), true);
  }

  private static PublicationImpactService impact(EntityManager em, ConfigurationAuthorization authorization) throws Exception {
    var impact = new PublicationImpactService();
    impact.versions = inject(new ConfigurationVersionDao(), "em", em);
    impact.types = inject(new nl.saxion.e6.recondition.repository.DeviceTypeDao(), "em", em);
    impact.organizations = inject(new nl.saxion.e6.recondition.repository.OrganizationDao(), "em", em);
    impact.authorization = authorization;
    return impact;
  }

  private static long snapshot(EntityManager em) throws Exception {
    var user = new User();
    user.setId(1L);
    var identity = mock(SecurityIdentity.class);
    when(identity.getRealUser()).thenReturn(user);
    var resolver = new WorkflowSnapshotResolver();
    resolver.versions = inject(new ConfigurationVersionDao(), "em", em);
    resolver.payloads = inject(inject(new ConfigurationPayloadDao(), "em", em), "identity", identity);
    resolver.objectMapper = new ObjectMapper();
    return resolver.resolveAndPersist(em.find(DeviceType.class, 1L), em.find(Organization.class, 1L)).getId();
  }

  private static void verifyPayload(DataSource source, long id, String version, String rule) throws Exception {
    try (var connection = source.getConnection();
        var statement = connection.prepareStatement("select payload, schema_version from configuration_payload where id = ?")) {
      statement.setLong(1, id);
      try (var rows = statement.executeQuery()) {
        assertTrue(rows.next(), "snapshot must be committed");
        var json = new ObjectMapper().readTree(rows.getString(1));
        assertEquals("workflow-snapshot/1", rows.getString(2));
        assertEquals(version, json.path("global").path("versionId").asText());
        assertEquals(rule, json.path("sections").get(0).path("rules").get(0).path("ruleId").asText());
        assertFalse(rows.next());
      }
    }
  }

  private static int pid(EntityManager em) {
    return ((Number) em.createNativeQuery("select pg_backend_pid()").getSingleResult()).intValue();
  }

  private static void assertBlockedBy(DataSource source, int waiting, int blocker) throws Exception {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (System.nanoTime() < deadline) {
      try (var connection = source.getConnection();
          var statement = connection.prepareStatement("select ? = any(pg_blocking_pids(?))")) {
        statement.setInt(1, blocker);
        statement.setInt(2, waiting);
        try (var rows = statement.executeQuery()) {
          rows.next();
          if (rows.getBoolean(1)) return;
        }
      }
      Thread.sleep(25);
    }
    throw new AssertionError("waiting transaction was not blocked by the gate holder");
  }

  private static <T> T inject(T target, String name, Object value) throws Exception {
    var field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
    return target;
  }
}