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
  void candidateQueriesAndResolutionFailClosed() throws Exception {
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
          for (var device : List.of(type, otherFamily)) {
            assertTrue(assertThrows(IllegalStateException.class,
                () -> dao.findPublished(device, null, ConfigSetScopeType.GLOBAL)).getMessage().contains("temporarily unavailable"));
            assertTrue(assertThrows(IllegalStateException.class,
                () -> dao.findDrafts(device, null, ConfigSetScopeType.GLOBAL)).getMessage().contains("temporarily unavailable"));
          }
          var resolver = new WorkflowSnapshotResolver();
          resolver.versions = dao;
          var org = em.find(Organization.class, 1L);
          assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.resolve(type, org));
          resolver.authorization = mock(ConfigurationAuthorization.class);
          when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, 1L));
          assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.preview(type, org));
          assertThrows(IllegalStateException.class, () -> dao.findPublished(type, org, ConfigSetScopeType.ORGANIZATION));
          em.getTransaction().rollback();
        } finally {
          if (em.getTransaction().isActive()) em.getTransaction().rollback();
          em.close();
        }
      }
    }
  }

  @Test
  void previewConsistentDuringAuthoringAndRollback() throws Exception {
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
        s.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (1, 1, 'ORGANIZATION', 1, 'test', now(), 1)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, '1.0.0', false, false, now(), 1)");
        if (mutation != Mutation.CREATE) s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (2, 1, 2, 'DRAFT', 0, '1.0.0', false, false, now(), 1)");
        s.execute("UPDATE configuration_version SET type_uses_family = false");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (1, 'Old', 'old', 'SAFETY_GATE', false, 'YES', 0, now(), 1, true), (2, 'New', 'new', 'SAFETY_GATE', false, 'YES', 0, now(), 1, true)");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (1, 1, 'check', 'REPLACE', 1, 0, now(), 1)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (1, 1, 1)");
        if (mutation != Mutation.CREATE) {
          s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (2, 2, 'check', 'REPLACE', 1, 0, now(), 1)");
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
          long firstPayload = 0;
          if (writerFirst) {
            mutate(first, mutation);
          } else {
            firstPayload = preview(first);
          }
          int blocker = pid(first);
          var waitingPid = new CompletableFuture<Integer>();
          var waiting = executor.submit(() -> {
            var second = factory.createEntityManager();
            try (var secondCdi = auditCdi(second)) {
              second.getTransaction().begin();
              waitingPid.complete(pid(second));
              long id = 0;
              if (writerFirst) {
                id = preview(second);
              } else {
                mutate(second, mutation);
              }
              second.getTransaction().commit();
              return id;
            } finally {
              if (second.getTransaction().isActive()) second.getTransaction().rollback();
              second.close();
            }
          });
          try {
            assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker);
          } finally {
            if (rollback) first.getTransaction().rollback();
            else first.getTransaction().commit();
          }
          long secondPayload = waiting.get(10, TimeUnit.SECONDS);
          long selected = writerFirst ? secondPayload : firstPayload;
          if (!writerFirst && rollback) assertPayloadAbsent(source, selected);
          else {
            boolean changedBeforePreview = writerFirst && !rollback;
            assertPreviewContent(source, selected, mutation, changedBeforePreview);
          }
          String pinned = !writerFirst && rollback ? null : payload(source, selected);
          first.clear();
          first.getTransaction().begin();
          long latest = preview(first);
          first.getTransaction().commit();
          boolean committed = !writerFirst || !rollback;
          assertPreviewContent(source, latest, mutation, committed);
          if (pinned != null) assertEquals(pinned, payload(source, selected));
          try (var connection = source.getConnection(); var statement = connection.createStatement()) {
            if (mutation == Mutation.CREATE) {
              try (var rows = statement.executeQuery("select count(*) from configuration_version where status = 'DRAFT'")) {
                assertTrue(rows.next());
                assertEquals(committed ? 1 : 0, rows.getInt(1));
              }
            } else if (mutation == Mutation.EDIT) {
              try (var rows = statement.executeQuery("select rule_id from config_section_rule where configuration_section_id = 2")) {
                assertTrue(rows.next());
                assertEquals(committed ? 2 : 1, rows.getLong(1));
              }
            } else {
              try (var rows = statement.executeQuery("select status from configuration_version where id = 2")) {
                assertTrue(rows.next());
                assertEquals(committed ? "PUBLISHED" : "DRAFT", rows.getString(1));
              }
            }
          }
        } finally {
          if (first.getTransaction().isActive()) first.getTransaction().rollback();
          first.close();
        }
      }
    }
  }

  private static void assertPreviewContent(DataSource source, long id, Mutation mutation, boolean committed)
      throws Exception {
    var json = new ObjectMapper().readTree(payload(source, id));
    var type = json.path("type");
    String expectedVersion = mutation == Mutation.CREATE ? (committed ? "3" : "1") : "2";
    assertEquals(expectedVersion, type.path("versionId").asText());
    var content = new ObjectMapper().readTree(type.path("content").asText());
    assertEquals(mutation == Mutation.CREATE && !committed || mutation == Mutation.PUBLISH && committed
        ? "PUBLISHED" : "DRAFT", content.path("status").asText());
    assertEquals(mutation == Mutation.EDIT && committed ? "new" : "old",
        json.path("sections").get(0).path("rules").get(0).path("ruleId").asText());
    assertTrue(json.path("family").isNull());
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
        service.updateSection(2L, 2L, new SectionWriteRequest("check", OverrideModeType.REPLACE, true, 1, List.of(2L), 0));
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
  void previewSelectsLatestLocalDraftAndPublishedFamilyWithoutOtherOrganizationsOrGlobal() throws Exception {
    String url = System.getenv("TEST_POSTGRES_URL");
    assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
    try (var database = new PostgresTestDatabase(url)) {
      var source = database.source();
      Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
      database.clearSeedData();
      try (var connection = source.getConnection(); var s = connection.createStatement()) {
        s.execute("INSERT INTO device_family(id) VALUES (1), (2)");
        s.execute("INSERT INTO device_type(id, device_family) VALUES (1, 1), (2, 2)");
        s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (1, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0), (2, 'other', 'Other', 'other.test', 'other', 'ACTIVE', 0)");
        s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (1, 1, 'a@b', 'i', 's', 'ACTIVE')");
        s.execute("INSERT INTO configuration_set(id, device_family_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (1, 1, 'ORGANIZATION', 1, 'family', now(), 1)");
        s.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (2, 1, 'ORGANIZATION', 1, 'type', now(), 1), (3, 1, 'ORGANIZATION', 2, 'other', now(), 1), (4, 1, 'GLOBAL', null, 'global', now(), 1), (5, 2, 'ORGANIZATION', 1, 'unrelated', now(), 1)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, false, false, now(), 1), (2, 2, 1, 'PUBLISHED', 0, false, false, now(), 1), (3, 2, 2, 'DRAFT', 0, false, false, now(), 1), (4, 2, 3, 'DRAFT', 0, false, false, now(), 1), (5, 3, 100, 'DRAFT', 0, false, false, now(), 1), (6, 4, 100, 'DRAFT', 0, false, false, now(), 1), (7, 5, 100, 'DRAFT', 0, false, false, now(), 1)");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (1, 'Check', 'check', 'SAFETY_GATE', false, 'YES', 0, now(), 1, true)");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (1, 1, 'check', 'REPLACE', 1, 0, now(), 1)");
        s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (1, 1, 1)");
      }
      try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
          var em = factory.createEntityManager()) {
        em.getTransaction().begin();
        long id = preview(em);
        em.getTransaction().commit();
        var json = new ObjectMapper().readTree(payload(source, id));
        assertEquals("1", json.path("family").path("versionId").asText());
        assertEquals("4", json.path("type").path("versionId").asText());
        assertEquals("DRAFT", new ObjectMapper().readTree(json.path("type").path("content").asText()).path("status").asText());
        assertEquals("check", json.path("sections").get(0).path("rules").get(0).path("ruleId").asText());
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
          em.getTransaction().commit();
          assertPayloadCount(source, 0);
          try (var connection = source.getConnection(); var s = connection.createStatement()) {
            s.execute("INSERT INTO configuration_set(id, device_family_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (1, 1, 'ORGANIZATION', 1, 'family', now(), 1)");
            s.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (2, 1, 'ORGANIZATION', 1, 'type', now(), 1)");
            s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, published_at, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, false, false, '2025-02-01', now(), 1), (2, 2, 1, 'DRAFT', 0, false, false, '2025-01-01', now(), 1)");
            s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1)");
            s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (1, 'Check', 'check', 'SAFETY_GATE', false, 'YES', 0, now(), 1, true)");
            s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (1, 1, 'check', 'REPLACE', 1, 0, now(), 1), (2, 2, 'check', 'REPLACE', 1, 0, now(), 1)");
            s.execute("INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (1, 1, 1), (2, 1, 1)");
            s.execute("INSERT INTO media_asset(id, media_type, storage_uri) VALUES (1, 'IMAGE', 'test')");
          }
          em.clear();
          em.getTransaction().begin();
          long familyPayload = snapshot(em);
          em.getTransaction().commit();
          assertSelectedPayload(source, familyPayload, "family", "1");
          try (var connection = source.getConnection(); var s = connection.createStatement()) {
            s.execute("UPDATE configuration_version SET status = 'PUBLISHED', type_uses_family = false WHERE id = 2");
          }
          em.clear();
          em.getTransaction().begin();
          long typePayload = snapshot(em);
          em.getTransaction().commit();
          assertSelectedPayload(source, typePayload, "type", "2");
          assertSelectedPayload(source, familyPayload, "family", "1");
          for (String mode : List.of("INHERIT", "MERGE", "APPEND")) {
            try (var connection = source.getConnection(); var s = connection.createStatement()) {
              s.execute("UPDATE configuration_section SET override_mode = '" + mode + "' WHERE id = 2");
            }
            em.clear();
            em.getTransaction().begin();
            assertThrows(IllegalArgumentException.class, () -> snapshotSources(em, null, 2L));
            em.getTransaction().rollback();
          }
          try (var connection = source.getConnection(); var s = connection.createStatement()) {
            s.execute("UPDATE configuration_section SET override_mode = 'REPLACE' WHERE id = 2");
            s.execute("UPDATE configuration_version SET final_photo_required = true WHERE id = 2");
            s.execute("UPDATE rule SET photo_required = true WHERE id = 1");
          }
          em.clear();
          em.getTransaction().begin();
          long photoPayload = snapshotSources(em, null, 2L);
          var photoSnapshot = new ObjectMapper().readTree(em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationPayload.class, photoPayload).getPayload());
          assertTrue(photoSnapshot.path("finalPhotoRequired").asBoolean());
          assertTrue(photoSnapshot.path("sections").get(0).path("rules").get(0).path("photoRequired").asBoolean());
          em.getTransaction().rollback();
          for (String change : List.of(
              "INSERT INTO configuration_media_reference(configuration_version_id, media_asset_id, section_definition, usage_role) VALUES (2, 1, 'check', 'REFERENCE')")) {
            try (var connection = source.getConnection(); var s = connection.createStatement()) {
              s.execute(change);
            }
            em.clear();
            em.getTransaction().begin();
            assertThrows(IllegalArgumentException.class, () -> snapshotSources(em, null, 2L));
            em.getTransaction().rollback();
            try (var connection = source.getConnection(); var s = connection.createStatement()) {
              s.execute("UPDATE configuration_version SET final_photo_required = false WHERE id = 2");
              s.execute("UPDATE rule SET photo_required = false WHERE id = 1");
              s.execute("DELETE FROM configuration_media_reference WHERE configuration_version_id = 2");
            }
          }
          assertSelectedPayload(source, typePayload, "type", "2");
          assertPayloadCount(source, 2);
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

  private static void assertSelectedPayload(DataSource source, long id, String sourceName, String version) throws Exception {
    var json = new ObjectMapper().readTree(payload(source, id));
    assertEquals(2, json.path("formatVersion").asInt());
    assertEquals(version, json.path(sourceName).path("versionId").asText());
    assertFalse(json.path("sections").get(0).path("rules").isEmpty());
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
        s.execute("UPDATE configuration_version SET type_uses_family = false WHERE id = 2");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1), ('unused', 'Unused', 'SAFETY_CHECK', 0, now(), 1)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by) VALUES (1, 'Base', 'base', 'SAFETY_GATE', false, 'YES', 0, now(), 1), (2, 'Override', 'override', 'SAFETY_GATE', false, 'YES', 0, now(), 1), (3, 'Unrelated', 'unrelated', 'SAFETY_GATE', false, 'YES', 0, now(), 1)");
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
          assertTrue(snapshot(em) > 0);
          em.getTransaction().rollback();
          assertPayloadCount(source, 0);
          em.getTransaction().begin();
          long payload = snapshotSources(em, 1L, 2L);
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
            var failure = assertThrows(IllegalArgumentException.class, () -> snapshotSources(em, 1L, 2L));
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
  void simulatedPublicationBeforeSnapshotUsesCommittedVersion() throws Exception {
    exercise(true);
  }

  @Test
  void snapshotBeforeSimulatedPublicationKeepsOldVersion() throws Exception {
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
        s.execute("INSERT INTO configuration_set(id, device_type_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (1, 1, 'ORGANIZATION', 1, 'test', now(), 1)");
        s.execute("INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (1, 1, 1, 'PUBLISHED', 0, false, false, now(), 1), (2, 1, 2, 'DRAFT', 0, false, false, now(), 1)");
        s.execute("UPDATE configuration_version SET schema_version = '1.0.0', type_uses_family = false");
        s.execute("INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 1)");
        s.execute("INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by) VALUES (1, 'Old', 'old', 'SAFETY_GATE', false, 'YES', 0, now(), 1), (2, 'New', 'new', 'SAFETY_GATE', false, 'YES', 0, now(), 1)");
        s.execute("UPDATE rule SET global = true");
        s.execute("INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (1, 1, 'check', 'REPLACE', 1, 0, now(), 1), (2, 2, 'check', 'REPLACE', 1, 0, now(), 1)");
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
            simulatePublication(first);
          } else {
            firstPayload = snapshot(first);
          }
          int blocker = pid(first);
          var waitingPid = new CompletableFuture<Integer>();
          var waiting = executor.submit(() -> {
            EntityManager second = factory.createEntityManager();
            try {
              second.getTransaction().begin();
              waitingPid.complete(pid(second));
              long id = 0;
              if (publisherFirst) {
                id = snapshot(second);
              } else {
                simulatePublication(second);
              }
              second.getTransaction().commit();
              return id;
            } finally {
              if (second.getTransaction().isActive()) second.getTransaction().rollback();
              second.close();
            }
          });
          try {
            assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker);
          } finally {
            first.getTransaction().commit();
          }
          long secondPayload = waiting.get(10, TimeUnit.SECONDS);
          assertSelectedPayload(source, publisherFirst ? secondPayload : firstPayload, "type", publisherFirst ? "2" : "1");
          assertEquals(publisherFirst ? "new" : "old", new ObjectMapper().readTree(payload(source,
              publisherFirst ? secondPayload : firstPayload)).path("sections").get(0).path("rules").get(0).path("ruleId").asText());
          first.clear();
          first.getTransaction().begin();
          long latest = snapshot(first);
          first.getTransaction().commit();
          assertSelectedPayload(source, latest, "type", "2");
          assertSelectedPayload(source, publisherFirst ? secondPayload : firstPayload, "type", publisherFirst ? "2" : "1");
          try (var connection = source.getConnection(); var statement = connection.createStatement();
              var rows = statement.executeQuery("select id, status from configuration_version order by id")) {
            assertTrue(rows.next());
            assertEquals(1, rows.getLong(1));
            assertEquals("RETIRED", rows.getString(2));
            assertTrue(rows.next());
            assertEquals(2, rows.getLong(1));
            assertEquals("PUBLISHED", rows.getString(2));
            assertFalse(rows.next());
          }
        } finally {
          if (first.getTransaction().isActive()) first.getTransaction().rollback();
          first.close();
        }
      }
    }
  }

  // Production publication is blocked; this models only its gate and status changes.
  private static void simulatePublication(EntityManager em) throws Exception {
    inject(new ConfigurationVersionDao(), "em", em).lockPublicationGate();
    em.createNativeQuery("update configuration_version set status = 'RETIRED' where id = 1").executeUpdate();
    em.createNativeQuery("update configuration_version set status = 'PUBLISHED' where id = 2").executeUpdate();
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
    inject(service, "authorization", authorization);
    var impact = impact(em, authorization);
    var report = impact.calculate(2L);
    service.publish(1L, 2L, report.candidateRevision(), report.fingerprint(), true);
  }

  private static PublicationImpactService impact(EntityManager em, ConfigurationAuthorization authorization) throws Exception {
    var impact = new PublicationImpactService();
    impact.versions = inject(new ConfigurationVersionDao(), "em", em);
    impact.types = inject(new nl.saxion.e6.recondition.repository.DeviceTypeDao(), "em", em);
    impact.resolver = new WorkflowSnapshotResolver();
    impact.resolver.objectMapper = new ObjectMapper();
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

  private static long snapshotSources(EntityManager em, Long globalId, Long organizationId) throws Exception {
    var user = new User();
    user.setId(1L);
    var identity = mock(SecurityIdentity.class);
    when(identity.getRealUser()).thenReturn(user);
    var resolver = new WorkflowSnapshotResolver();
    resolver.payloads = inject(inject(new ConfigurationPayloadDao(), "em", em), "identity", identity);
    resolver.objectMapper = new ObjectMapper();
    return resolver.persist(resolver.resolveVersions(
        globalId == null ? null : em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, globalId),
        organizationId == null ? null : em.find(nl.saxion.e6.recondition.domain.entity.ConfigurationVersion.class, organizationId))).getId();
  }

  private static void assertPayloadCount(DataSource source, int expected) throws Exception {
    try (var connection = source.getConnection(); var statement = connection.createStatement();
        var rows = statement.executeQuery("SELECT count(*) FROM configuration_payload")) {
      assertTrue(rows.next());
      assertEquals(expected, rows.getInt(1));
    }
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