package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.domain.entity.*;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import org.junit.jupiter.api.Test;

class WorkflowSnapshotResolverTest {
  private final WorkflowSnapshotResolver resolver = new WorkflowSnapshotResolver();

  WorkflowSnapshotResolverTest() {
    resolver.objectMapper = new ObjectMapper();
    resolver.versions = mock(ConfigurationVersionDao.class);
    resolver.payloads = mock(ConfigurationPayloadDao.class);
    resolver.authorization = mock(ConfigurationAuthorization.class);
  }

  @Test
  void previewSelectsLatestDraftPerSetAndPublishedFallbackUnderGate() throws Exception {
    var device = new DeviceType();
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(false, 1L));
    var familyPublished = version(1, executableSection(1, "family"));
    var typePublished = version(2, executableSection(2, "type"));
    typePublished.getConfigurationSet().setDeviceType(device);
    var oldDraft = version(3, executableSection(3, "old"));
    var latestDraft = version(4, executableSection(4, "latest"));
    oldDraft.setConfigurationSet(typePublished.getConfigurationSet());
    latestDraft.setConfigurationSet(typePublished.getConfigurationSet());
    oldDraft.setVersionNumber(2);
    latestDraft.setVersionNumber(3);
    when(resolver.versions.publishedForOrganization(device, org)).thenReturn(List.of(typePublished, familyPublished));
    when(resolver.versions.findDrafts(device, org, ConfigSetScopeType.ORGANIZATION))
        .thenReturn(List.of(latestDraft, oldDraft));

    var snapshot = resolver.preview(device, org);
    assertEquals("1", snapshot.family().versionId());
    assertEquals("4", snapshot.type().versionId());
    var order = inOrder(resolver.versions);
    order.verify(resolver.versions).lockPublicationGate();
    order.verify(resolver.versions).publishedForOrganization(device, org);
    order.verify(resolver.versions).findDrafts(device, org, ConfigSetScopeType.ORGANIZATION);
    verifyNoMoreInteractions(resolver.versions);
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void previewUsesSelectedDraftFlagsAndRejectsInvalidWithoutFallback() throws Exception {
    var device = new DeviceType();
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(false, 1L));
    var family = version(1, executableSection(1, "family"));
    var type = version(2, executableSection(2, "type"));
    type.getConfigurationSet().setDeviceType(device);
    var draft = version(3, executableSection(3, "draft"));
    draft.setConfigurationSet(type.getConfigurationSet());
    draft.setTypeUsesFamily(false);
    when(resolver.versions.publishedForOrganization(device, org)).thenReturn(List.of(family, type));
    when(resolver.versions.findDrafts(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(draft));
    var snapshot = resolver.preview(device, org);
    assertNull(snapshot.family());
    assertEquals("3", snapshot.type().versionId());
    draft.setFinalPhotoRequired(null);
    assertFalse(resolver.preview(device, org).finalPhotoRequired());
    draft.setFinalPhotoRequired(false);
    draft.setTypeUsesFamily(true);
    when(resolver.versions.publishedForOrganization(device, org)).thenReturn(List.of(type));
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.preview(device, org));
    family.setFamilyOnlyStart(false);
    when(resolver.versions.publishedForOrganization(device, org)).thenReturn(List.of(family));
    when(resolver.versions.findDrafts(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of());
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.preview(device, org));
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void resolvesPhotoSettingsFromEffectiveFamilyAndTypeAndPinsThem() throws Exception {
    var section = executableSection(1, "inspection");
    var family = version(1, section);
    var type = version(2);
    family.setIntakePhotoRequired(null);
    family.setFinalPhotoRequired(null);
    type.setIntakePhotoRequired(null);
    type.setFinalPhotoRequired(null);
    type.setTypeUsesFamily(true);
    var selection = new WorkflowSnapshotResolver.Selection(List.of(family), List.of(type));
    var defaults = resolver.resolveSelection(selection);
    assertFalse(defaults.intakePhotoRequired());
    assertFalse(defaults.finalPhotoRequired());
    assertFalse(defaults.sections().getFirst().rules().getFirst().photoRequired());

    family.setIntakePhotoRequired(true);
    family.setFinalPhotoRequired(true);
    section.getRules().getFirst().getRule().setPhotoRequired(true);
    var inherited = resolver.resolveSelection(selection);
    assertTrue(inherited.intakePhotoRequired());
    assertTrue(inherited.finalPhotoRequired());
    assertTrue(inherited.sections().getFirst().rules().getFirst().photoRequired());
    assertEquals(inherited, resolver.objectMapper.readValue(
        resolver.objectMapper.writeValueAsString(inherited), WorkflowSnapshot.class));

    type.setIntakePhotoRequired(false);
    var overridden = resolver.resolveSelection(selection);
    assertFalse(overridden.intakePhotoRequired());
    assertTrue(overridden.finalPhotoRequired());
    family.setFinalPhotoRequired(false);
    assertTrue(overridden.finalPhotoRequired());
    type.setTypeUsesFamily(false);
    type.setFinalPhotoRequired(null);
    type.setConfigurationSections(List.of(executableSection(2, "type")));
    var standalone = resolver.resolveSelection(selection);
    assertFalse(standalone.intakePhotoRequired());
    assertFalse(standalone.finalPhotoRequired());
    assertNull(standalone.family());
  }

  @Test
  void pinsMergedStatusInstructionsAndRetainsThemAcrossSerialization() throws Exception {
    var global = version(1, executableSection(1, "inspection"));
    var org = version(2);
    var globalInstructions = new HashMap<String, Object>();
    globalInstructions.put("ON_HOLD", "global hold");
    globalInstructions.put("ESCALATED", "global escalation");
    globalInstructions.put("SCRAPPED", "   ");
    global.setMetadata(Map.of("statusInstructions", globalInstructions, "other", "preserved"));
    var orgInstructions = new HashMap<String, Object>();
    orgInstructions.put("ON_HOLD", "organization hold");
    orgInstructions.put("ESCALATED", "  ");
    orgInstructions.put("COMPLETED", "organization completed");
    org.setMetadata(Map.of("statusInstructions", orgInstructions));

    var snapshot = resolver.resolveVersions(global, org);
    var expected = Map.of("ON_HOLD", "organization hold", "ESCALATED", "global escalation",
        "COMPLETED", "organization completed");
    assertEquals(expected, snapshot.statusInstructions());
    assertThrows(UnsupportedOperationException.class, () -> snapshot.statusInstructions().put("X", "changed"));
    globalInstructions.put("ESCALATED", "changed");
    orgInstructions.put("ON_HOLD", "changed");
    assertEquals(expected, snapshot.statusInstructions());
    var json = resolver.objectMapper.writeValueAsString(snapshot);
    assertEquals(expected, resolver.objectMapper.readValue(json, WorkflowSnapshot.class).statusInstructions());
    assertTrue(snapshot.global().content().contains("preserved"));
  }

  @Test
  void oldSnapshotsAndMissingInstructionMetadataHaveEmptyInstructions() throws Exception {
    var snapshot = resolver.resolveVersions(version(1, executableSection(1, "inspection")), null);
    assertEquals(Map.of(), snapshot.statusInstructions());
    var tree = (com.fasterxml.jackson.databind.node.ObjectNode) resolver.objectMapper.valueToTree(snapshot);
    tree.remove("statusInstructions");
    var restored = resolver.objectMapper.treeToValue(tree, WorkflowSnapshot.class);
    assertEquals(Map.of(), restored.statusInstructions());
    assertThrows(UnsupportedOperationException.class, () -> restored.statusInstructions().put("X", "value"));
  }

  @Test
  void handlesSingleLayerAndCopiesInstructionMap() {
    var org = version(1, executableSection(1, "inspection"));
    var instructions = new HashMap<String, Object>();
    instructions.put("IN_REPAIR", "repair");
    instructions.put("ON_HOLD", null);
    instructions.put("SCRAPPED", 42);
    org.setMetadata(Map.of("statusInstructions", instructions));
    assertEquals(Map.of("IN_REPAIR", "repair"), resolver.resolveVersions(null, org).statusInstructions());
    org.setMetadata(Map.of("statusInstructions", "not a map"));
    assertEquals(Map.of(), resolver.resolveVersions(null, org).statusInstructions());

    var mutable = new HashMap<>(Map.of("ON_HOLD", "original"));
    var snapshot = new WorkflowSnapshot(1, new WorkflowSnapshot.Source("1", "{}"), null, List.of(), mutable);
    mutable.put("ON_HOLD", "changed");
    assertEquals("original", snapshot.statusInstructions().get("ON_HOLD"));
  }

  @Test
  void previewEnforcesOwnOrganizationBeforeReadingConfigurations() {
    var org = new Organization();
    org.setId(2L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, 1L));
    assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> resolver.preview(new DeviceType(), org));
    verifyNoInteractions(resolver.versions, resolver.payloads);
  }

  @Test
  void unavailableGatesPreventPersistenceAndValidateInputs() throws Exception {
    var device = new DeviceType();
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(false, 1L));
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class,
        () -> resolver.resolveAndPersist(device, org));
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class,
        () -> resolver.previewAndPersist(device, org));
    assertThrows(NullPointerException.class, () -> resolver.resolve(null, org));
    assertThrows(NullPointerException.class, () -> resolver.resolve(device, null));
    assertThrows(NullPointerException.class, () -> resolver.preview(null, org));
    assertThrows(NullPointerException.class, () -> resolver.preview(device, null));
    org.setId(2L);
    assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> resolver.previewAndPersist(device, org));
    verify(resolver.versions, times(2)).lockPublicationGate();
    verify(resolver.versions, times(2)).publishedForOrganization(device, org);
    verifyNoInteractions(resolver.payloads);
    verify(resolver.authorization, times(2)).access();
  }

  @Test
  void previewGateDoesNotSelectTypeOrDraftSources() throws Exception {
    var device = new DeviceType();
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(false, 1L));
    var familyDraft = version(1, executableSection(1, "family"));
    var typePublished = version(2, executableSection(2, "type"));
    typePublished.getConfigurationSet().setDeviceType(device);
    when(resolver.versions.findDrafts(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(familyDraft));
    when(resolver.versions.findPublished(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(typePublished));
    assertEquals("2", resolver.resolveVersions(null, typePublished).organization().versionId());
    var typeDraft = version(3, executableSection(3, "draft"));
    typeDraft.getConfigurationSet().setDeviceType(device);
    when(resolver.versions.findDrafts(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(familyDraft, typeDraft));
    assertEquals("3", resolver.resolveVersions(null, typeDraft).organization().versionId());
    assertEquals("3", resolver.preview(device, org).type().versionId());
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void administratorPreviewGatePreservesExplicitGlobalSourceContent() throws Exception {
    var device = new DeviceType();
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, 1L));
    var section = executableSection(1, "global");
    var draft = version(1, section);
    when(resolver.versions.findDrafts(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(draft));
    var snapshot = resolver.resolveVersions(draft, null);
    assertEquals("1", snapshot.global().versionId());
    var content = snapshot.global().content();
    section.getSectionDefinition().setDisplayName("changed");
    assertEquals(content, snapshot.global().content());
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.preview(device, org));
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void previewGateDoesNotFallBackToDraftOrPublished() throws Exception {
    var device = new DeviceType();
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(false, 1L));
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.preview(device, org));
    var published = version(1, executableSection(1, "published"));
    var draft = version(2, executableSection(2, "draft"));
    draft.setConfigurationSet(published.getConfigurationSet());
    when(resolver.versions.findPublished(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(published));
    assertEquals("1", resolver.resolveVersions(null, published).organization().versionId());
    when(resolver.versions.findDrafts(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(draft));
    assertEquals("2", resolver.resolveVersions(null, draft).organization().versionId());
    assertEquals("2", resolver.preview(device, org).family().versionId());
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void previewSubstitutesLatestDraftBeforeApplicabilityFiltering() throws Exception {
    var device = new DeviceType();
    device.setId(1L);
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, 1L));
    var published = version(10, executableSection(10, "published"));
    var olderDraft = version(11, executableSection(11, "older"));
    var latestDraft = version(12, executableSection(12, "latest"));
    olderDraft.setConfigurationSet(published.getConfigurationSet());
    latestDraft.setConfigurationSet(published.getConfigurationSet());
    olderDraft.setVersionNumber(2);
    latestDraft.setVersionNumber(3);
    when(resolver.versions.findPublished(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(published));
    when(resolver.versions.findDrafts(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(latestDraft, olderDraft));
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.preview(device, org));
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.resolve(device, org));
    verify(resolver.versions, times(2)).publishedForOrganization(device, org);
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void previewGateDoesNotInspectConflictingFamilySets() {
    var device = new DeviceType();
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, 1L));
    var first = version(20, executableSection(20, "first"));
    var second = version(10, executableSection(10, "second"));
    when(resolver.versions.findDrafts(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(first, second));
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.preview(device, org));
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void previewRejectsMissingOrganizationAndAuthorizationFailureBeforeReading() {
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(false, null))
        .thenThrow(new jakarta.ws.rs.ForbiddenException());
    assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> resolver.preview(new DeviceType(), org));
    assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> resolver.preview(new DeviceType(), org));
    verifyNoInteractions(resolver.versions, resolver.payloads);
  }

  @Test
  void supervisorPreviewIsUnavailableAndCannotAccessAnotherOrganization() throws Exception {
    var device = new DeviceType();
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(false, 1L));
    var published = version(1, executableSection(1, "global"));
    when(resolver.versions.findPublished(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(published));
    assertEquals("1", resolver.resolveVersions(published, null).global().versionId());
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.preview(device, org));
    var other = new Organization();
    other.setId(2L);
    assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> resolver.preview(device, other));
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void explicitLayersRetainSourceContentsWhileSelectionAndPreviewAreUnavailable() throws Exception {
    var device = new DeviceType();
    var org = new Organization();
    org.setId(1L);
    var globalPublished = version(10, executableSection(10, "global-published"));
    var globalDraft = version(11, executableSection(11, "global-draft"));
    var orgPublished = version(20, executableSection(20, "org-published"));
    var orgDraft = version(21, executableSection(21, "org-draft"));
    globalDraft.setConfigurationSet(globalPublished.getConfigurationSet());
    orgDraft.setConfigurationSet(orgPublished.getConfigurationSet());
    when(resolver.versions.findPublished(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(globalPublished));
    when(resolver.versions.findDrafts(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(globalDraft));
    when(resolver.versions.findPublished(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(orgPublished));
    when(resolver.versions.findDrafts(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(orgDraft));

    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(false, 1L));
    var supervisor = resolver.resolveVersions(globalPublished, orgDraft);
    assertEquals("10", supervisor.global().versionId());
    assertEquals("21", supervisor.organization().versionId());
    assertTrue(supervisor.global().content().contains("global-published"));
    assertTrue(supervisor.organization().content().contains("org-draft"));
    assertEquals(List.of("global-published", "org-draft"),
        supervisor.sections().stream().map(s -> s.displayName()).toList());
    assertEquals("21", resolver.preview(device, org).family().versionId());

    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, 1L));
    var admin = resolver.resolveVersions(globalDraft, orgDraft);
    assertEquals("11", admin.global().versionId());
    assertEquals("21", admin.organization().versionId());
    assertTrue(admin.global().content().contains("global-draft"));
    assertTrue(admin.organization().content().contains("org-draft"));
    globalDraft.getConfigurationSections().getFirst().getSectionDefinition().setDisplayName("changed");
    orgDraft.getConfigurationSections().getFirst().getSectionDefinition().setDisplayName("changed");
    assertTrue(admin.global().content().contains("global-draft"));
    assertTrue(admin.organization().content().contains("org-draft"));

    var published = resolver.resolveVersions(globalPublished, orgPublished);
    assertEquals("10", published.global().versionId());
    assertEquals("20", published.organization().versionId());
    assertEquals(List.of("global-published", "org-published"),
        published.sections().stream().map(s -> s.displayName()).toList());
    assertEquals("21", resolver.preview(device, org).family().versionId());
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.resolve(device, org));
    verify(resolver.versions, times(3)).publishedForOrganization(device, org);
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void adminPreviewDoesNotSelectTypeOrVersionPerLayer() throws Exception {
    var device = new DeviceType();
    var family = new DeviceFamily();
    device.setDeviceFamily(family);
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, 1L));
    var globalFamilyDraft = version(1, executableSection(1, "family-draft"));
    globalFamilyDraft.getConfigurationSet().setDeviceFamily(family);
    var globalTypePublished = version(2, executableSection(2, "type-published"));
    globalTypePublished.getConfigurationSet().setDeviceType(device);
    var orgFamilyPublished = version(3, executableSection(3, "family-published"));
    orgFamilyPublished.getConfigurationSet().setDeviceFamily(family);
    var orgTypeDraftOld = version(4, executableSection(4, "type-draft-old"));
    var orgTypeDraftNew = version(5, executableSection(5, "type-draft-new"));
    var orgTypeDraftTie = version(6, executableSection(6, "type-draft-tie"));
    for (var draft : List.of(orgTypeDraftOld, orgTypeDraftNew, orgTypeDraftTie)) {
      draft.getConfigurationSet().setDeviceType(device);
    }
    orgTypeDraftOld.setVersionNumber(1);
    orgTypeDraftNew.setVersionNumber(2);
    orgTypeDraftTie.setVersionNumber(2);
    when(resolver.versions.findDrafts(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(globalFamilyDraft));
    when(resolver.versions.findPublished(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(globalTypePublished));
    when(resolver.versions.findDrafts(device, org, ConfigSetScopeType.ORGANIZATION))
        .thenReturn(List.of(orgTypeDraftTie, orgTypeDraftOld, orgTypeDraftNew));
    when(resolver.versions.findPublished(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(orgFamilyPublished));
    var snapshot = resolver.resolveVersions(globalTypePublished, orgTypeDraftTie);
    assertEquals("2", snapshot.global().versionId());
    assertEquals("6", snapshot.organization().versionId());
    assertEquals(List.of("type-published", "type-draft-tie"),
        snapshot.sections().stream().map(s -> s.displayName()).toList());
    assertThrows(IllegalStateException.class, () -> resolver.preview(device, org));
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void explicitSourcesHandleMissingLayersAndRejectInvalidMergeWhilePreviewIsUnavailable() throws Exception {
    var device = new DeviceType();
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, 1L));
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.preview(device, org));
    var global = version(1, executableSection(1, "global"));
    when(resolver.versions.findPublished(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(global));
    var globalOnly = resolver.resolveVersions(global, null);
    assertEquals("1", globalOnly.global().versionId());
    assertNull(globalOnly.organization());

    when(resolver.versions.findPublished(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of());
    var organization = version(2, executableSection(2, "organization"));
    when(resolver.versions.findPublished(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(organization));
    var orgOnly = resolver.resolveVersions(null, organization);
    assertNull(orgOnly.global());
    assertEquals("2", orgOnly.organization().versionId());
    var invalid = executableSection(3, "unmatched");
    invalid.setOverrideMode(OverrideModeType.MERGE);
    var invalidDraft = version(3, invalid);
    invalidDraft.setConfigurationSet(organization.getConfigurationSet());
    invalidDraft.getConfigurationSet().setDeviceType(device);
    invalidDraft.setTypeUsesFamily(false);
    when(resolver.versions.findDrafts(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(invalidDraft));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(null, invalidDraft));
    when(resolver.versions.findPublished(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(global));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(global, invalidDraft));
    assertThrows(IllegalArgumentException.class, () -> resolver.preview(device, org));
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void resolvesOrganizationOnlyWithImmutableProvenance() throws Exception {
    var device = new DeviceType();
    var org = new Organization();
    var section = executableSection(2, "inspection");
    var version = version(2, section);
    when(resolver.versions.findPublished(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(version));
    var snapshot = resolver.resolveVersions(null, version);
    assertNull(snapshot.global());
    assertEquals("2", snapshot.organization().versionId());
    String content = snapshot.organization().content();
    section.getSectionDefinition().setDisplayName("changed");
    assertEquals(content, snapshot.organization().content());
    assertEquals("inspection", snapshot.sections().getFirst().displayName());
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.resolve(device, org));
    verify(resolver.versions).publishedForOrganization(device, org);
    verifyNoInteractions(resolver.payloads);
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(null, null));
    assertThrows(IllegalArgumentException.class,
        () -> new WorkflowSnapshot(WorkflowSnapshot.FORMAT_VERSION, null, null, List.of()));
  }

  @Test
  void rejectsUnmatchedRelativeOverrideModes() {
    for (var mode : List.of(OverrideModeType.INHERIT, OverrideModeType.MERGE, OverrideModeType.APPEND)) {
      var section = executableSection(2, "inspection");
      section.setOverrideMode(mode);
      assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(null, version(2, section)));
      assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(version(1), version(2, section)));
    }
  }

  @Test
  void organizationOnlyRejectsUnsupportedMedia() {
    var section = executableSection(2, "inspection");
    var org = version(2, section);
    org.getMediaReferences().add(new ConfigurationMediaAsset());
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(null, org));
    org.getMediaReferences().clear();
    section.getRules().getFirst().getRule().getMediaReferences().add(new RuleMediaAsset());
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(null, org));
  }

  @Test
  void rejectsMediaInEitherSourceEvenWhenOverriddenOrUnused() {
    var base = executableSection(1, "inspection");
    var override = executableSection(2, "inspection");
    var global = version(1, base);
    var org = version(2, override);
    assertNotNull(resolver.resolveVersions(global, org));
    for (var source : List.of(global, org)) {
      source.getMediaReferences().add(new ConfigurationMediaAsset());
      assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(global, org));
      source.getMediaReferences().clear();
    }
    for (var section : List.of(base, override)) {
      section.getRules().getFirst().getRule().getMediaReferences().add(new RuleMediaAsset());
      assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(global, org));
      section.getRules().getFirst().getRule().getMediaReferences().clear();
    }
    base.setOverrideMode(OverrideModeType.LOCKED);
    override.getRules().getFirst().getRule().getMediaReferences().add(new RuleMediaAsset());
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(global, org));
  }

  @Test
  void rejectsMediaOnRuleInSecondSection() {
    var first = executableSection(1, "inspection");
    var second = executableSection(2, "other");
    var global = version(1, first, second);
    assertEquals(2, resolver.resolveVersions(global, null).sections().size());
    second.getRules().getFirst().getRule().getMediaReferences().add(new RuleMediaAsset());
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(global, null));
  }

  @Test
  void rejectsWorkflowWhoseLastRuleIsRemovedByReplacement() {
    var base = section(1, "inspection");
    var rule = link("safety", "Safety", 0);
    rule.getRule().setId(1L);
    rule.getRule().setRuleType(RuleType.SAFETY_GATE);
    rule.getRule().setHazardousAnswer(WorkflowSnapshot.HazardousAnswer.YES);
    rule.setId(new ConfigSectionRuleId(1L, 1L));
    base.setRules(List.of(rule));
    var empty = section(2, "inspection");
    assertThrows(IllegalArgumentException.class,
        () -> resolver.resolveVersions(version(1, base), version(2, empty)));
    assertEquals(2, resolver.resolveVersions(version(1, section(3, "empty"), base), null)
        .sections().size());
  }

  @Test
  void preservesDistinctOccurrencesAndDeterministicProvenance() {
    var global = version(1, section(2, "other"), executableSection(1, "inspection"));
    var snapshot = resolver.resolveVersions(global, null);
    assertEquals(List.of("section:1", "section:2"), snapshot.sections().stream().map(s -> s.occurrenceId()).toList());
    assertEquals(snapshot, resolver.resolveVersions(version(1, executableSection(1, "inspection"), section(2, "other")), null));
    assertTrue(snapshot.global().content().contains("\"formatVersion\":3"));
  }

  @Test
  void rejectsDuplicateKeysWithinEitherSourceButAllowsOverrides() {
    var org = version(2, section(3, "inspection"));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(
        version(1, section(1, "inspection"), section(2, "inspection")), org));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(null,
        version(2, executableSection(3, "new"), section(4, "new"))));
    assertNotNull(resolver.resolveVersions(version(1, executableSection(1, "inspection")),
        version(2, executableSection(3, "inspection"))));
  }

  @Test
  void rejectsMissingScoringAndSafetyData() {
    var section = section(1, "inspection");
    var rule = new Rule();
    rule.setId(1L);
    rule.setRuleKey("rule");
    rule.setDisplayName("Rule");
    rule.setRuleType(RuleType.INSPECTION_POINT);
    rule.setPhotoRequired(false);
    var link = new ConfigSectionRule();
    link.setRule(rule);
    link.setId(new ConfigSectionRuleId(1L, 1L));
    link.setSortOrder(0);
    link.setScoreWeight(BigDecimal.ONE);
    section.setRules(List.of(link));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(version(1, section), null));
    rule.setRuleType(RuleType.SAFETY_GATE);
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(version(1, section), null));
  }

  @Test
  void mapsConfiguredScoringAndSafetyWithoutReinterpretingSources() throws Exception {
    var section = section(1, "inspection");
    section.setScoreLowerCutoff(BigDecimal.ONE);
    section.setScoreUpperCutoff(BigDecimal.TEN);
    var scored = link("score", "Score", 0);
    scored.getRule().setId(1L);
    scored.getRule().setRuleType(RuleType.INSPECTION_POINT);
    scored.setScoreWeight(new BigDecimal("2"));
    scored.setId(new ConfigSectionRuleId(1L, 1L));
    var safety = link("safety", "Safety", 1);
    safety.getRule().setId(2L);
    safety.getRule().setRuleType(RuleType.SAFETY_GATE);
    safety.getRule().setHazardousAnswer(WorkflowSnapshot.HazardousAnswer.YES);
    safety.setId(new ConfigSectionRuleId(1L, 2L));
    section.setRules(List.of(scored, safety));
    var snapshot = resolver.resolveVersions(version(1, section, section(3, "empty")), version(2));
    assertEquals(new BigDecimal("2"), snapshot.sections().getFirst().rules().getFirst().weight());
    assertTrue(snapshot.sections().getFirst().scrapOnAllScoredRulesFail());
    assertEquals(WorkflowSnapshot.HazardousAnswer.YES, snapshot.sections().getFirst().rules().getLast().hazardousAnswer());
    assertTrue(snapshot.global().content().contains("hazardousAnswer"));
    when(resolver.payloads.insertIfAbsent(anyString(), anyString(), anyString())).thenAnswer(invocation -> {
      var payload = new ConfigurationPayload();
      payload.setPayload(invocation.getArgument(0));
      payload.setSchemaVersion(invocation.getArgument(1));
      payload.setChecksum(invocation.getArgument(2));
      return payload;
    });
    var json = resolver.objectMapper.readTree(resolver.persist(snapshot).getPayload());
    assertEquals(1, json.path("formatVersion").asInt());
    assertEquals("1", json.path("global").path("versionId").asText());
    assertEquals("2", json.path("organization").path("versionId").asText());
    assertTrue(json.path("global").path("content").asText().contains("hazardousAnswer"));
    var mixed = json.path("sections").get(0);
    assertEquals("section:1", mixed.path("occurrenceId").asText());
    assertEquals("INSPECTION", mixed.path("phase").asText());
    assertEquals(1, mixed.path("scrapCutoff").asInt());
    assertEquals(10, mixed.path("escalationCutoff").asInt());
    assertTrue(mixed.path("scrapOnAllScoredRulesFail").asBoolean());
    assertEquals("INSPECTION_POINT", mixed.path("rules").get(0).path("type").asText());
    assertEquals(2, mixed.path("rules").get(0).path("weight").asInt());
    assertEquals("SAFETY_GATE", mixed.path("rules").get(1).path("type").asText());
    assertEquals("YES", mixed.path("rules").get(1).path("hazardousAnswer").asText());
    assertEquals("NORMAL", mixed.path("rules").get(1).path("safetyPriority").asText());
    assertTrue(json.path("sections").get(1).path("rules").isEmpty());
  }

  @Test
  void validatesEffectiveScoringAndDefaultsAcrossLayers() {
    var base = executableSection(1, "inspection");
    var safety = base.getRules().getFirst();
    var scored = link("action", "Action", 1);
    scored.getRule().setId(2L);
    scored.getRule().setRuleType(RuleType.APPROVED_ACTION);
    scored.setId(new ConfigSectionRuleId(1L, 2L));
    scored.setScoreWeight(BigDecimal.ZERO);
    base.setRules(List.of(safety, scored));
    var global = version(1, base, section(3, "empty"));
    var override = section(2, "inspection");
    override.setOverrideMode(OverrideModeType.MERGE);
    override.setScrapOnAllScoredRulesFail(false);
    var org = version(2, override);

    var unscored = resolver.resolveVersions(global, org).sections().getFirst();
    assertEquals(false, unscored.scrapOnAllScoredRulesFail());
    assertNull(unscored.scrapCutoff());
    assertEquals(WorkflowSnapshot.EscalationPriority.NORMAL, unscored.rules().getFirst().safetyPriority());
    safety.getRule().setSafetyPriority(WorkflowSnapshot.EscalationPriority.URGENT);
    assertEquals(WorkflowSnapshot.EscalationPriority.URGENT,
        resolver.resolveVersions(global, org).sections().getFirst().rules().getFirst().safetyPriority());

    scored.setScoreWeight(new BigDecimal("0.1"));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(global, org));
    override.setScoreLowerCutoff(BigDecimal.ZERO);
    override.setScoreUpperCutoff(BigDecimal.TEN);
    var effective = resolver.resolveVersions(global, org).sections().getFirst();
    assertEquals(new BigDecimal("0.1"), effective.rules().getLast().weight());
    assertEquals(BigDecimal.ZERO, effective.scrapCutoff());
    assertEquals(BigDecimal.TEN, effective.escalationCutoff());
    override.setScoreLowerCutoff(new BigDecimal("10.1"));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(global, org));
    override.setScoreLowerCutoff(BigDecimal.ONE);
    override.setScoreUpperCutoff(BigDecimal.ZERO);
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(global, org));
    override.setScoreUpperCutoff(null);
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(global, org));
  }

  @Test
  void validatesWeightsAndUnscoredCutoffPairsAndRejectsEmptyWorkflow() {
    var section = executableSection(1, "inspection");
    var safety = section.getRules().getFirst();
    var source = version(1, section);
    safety.setScoreWeight(new BigDecimal("-0.1"));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(source, null));
    safety.setScoreWeight(new BigDecimal("10.1"));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(source, null));
    safety.setScoreWeight(BigDecimal.TEN);
    section.setScoreLowerCutoff(BigDecimal.ONE);
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(source, null));
    section.setScoreUpperCutoff(BigDecimal.ONE);
    assertTrue(resolver.resolveVersions(source, null).sections().getFirst().scrapOnAllScoredRulesFail());
    section.setScoreLowerCutoff(new BigDecimal("-0.1"));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(source, null));
    assertThrows(IllegalArgumentException.class,
        () -> resolver.resolveVersions(version(2, section(2, "empty"), section(3, "also-empty")), null));
  }

  @Test
  void capturesRiskCharacteristicContentsAndKeepsOriginalSnapshot() throws Exception {
    var section = executableSection(1, "inspection");
    var risk = new RiskCharacteristic();
    risk.setId(42L);
    risk.setCode("BATTERY");
    risk.setCharacteristic("Swollen battery");
    risk.setPotentialHazard("Fire");
    risk.setExample("Bulging case");
    section.getRules().getFirst().getRule().setRiskCharacteristic(risk);
    var version = version(1, section);
    var original = resolver.resolveVersions(version, null);
    var mapper = new ObjectMapper();
    var source = mapper.readTree(original.global().content());
    assertEquals(3, source.path("formatVersion").asInt());
    var rule = source.path("sections").get(0).path("rules").get(0);
    var expected = mapper.readTree("""
        {"id":42,"code":"BATTERY","characteristic":"Swollen battery",
         "potentialHazard":"Fire","example":"Bulging case"}
        """);
    assertEquals(expected, rule.path("riskCharacteristic"));

    risk.setCode("CHANGED");
    risk.setCharacteristic("Changed");
    risk.setPotentialHazard(null);
    risk.setExample(null);
    var changed = resolver.resolveVersions(version, null);
    assertEquals(expected, mapper.readTree(original.global().content()).path("sections").get(0)
        .path("rules").get(0).path("riskCharacteristic"));
    assertEquals(mapper.readTree("""
        {"id":42,"code":"CHANGED","characteristic":"Changed",
         "potentialHazard":null,"example":null}
        """), mapper.readTree(changed.global().content()).path("sections").get(0)
        .path("rules").get(0).path("riskCharacteristic"));
    assertNotEquals(original.global().content(), changed.global().content());

    section.getRules().getFirst().getRule().setRiskCharacteristic(null);
    var absent = resolver.resolveVersions(version, null);
    assertTrue(mapper.readTree(absent.global().content()).path("sections").get(0)
        .path("rules").get(0).path("riskCharacteristic").isNull());
  }

  @Test
  void resolvesDifferentWeightsForOccurrencesOfTheSameRule() {
    var first = section(1, "inspection");
    var second = section(2, "other");
    for (var section : List.of(first, second)) {
      section.setScoreLowerCutoff(BigDecimal.ONE);
      section.setScoreUpperCutoff(BigDecimal.TEN);
    }
    var original = link("score", "Score", 0);
    original.getRule().setId(1L);
    original.getRule().setRuleType(RuleType.INSPECTION_POINT);
    original.setId(new ConfigSectionRuleId(1L, 1L));
    original.setScoreWeight(new BigDecimal("2"));
    var other = new ConfigSectionRule();
    other.setRule(original.getRule());
    other.setId(new ConfigSectionRuleId(2L, 1L));
    other.setScoreWeight(new BigDecimal("5"));
    first.setRules(List.of(original));
    second.setRules(List.of(other));
    var snapshot = resolver.resolveVersions(version(1, first, second), null);
    assertEquals(new BigDecimal("2"), snapshot.sections().getFirst().rules().getFirst().weight());
    assertEquals(new BigDecimal("5"), snapshot.sections().getLast().rules().getFirst().weight());
    assertTrue(snapshot.global().content().contains("\"weight\":2"));
    assertTrue(snapshot.global().content().contains("\"weight\":5"));
    other.setScoreWeight(null);
    var unscored = resolver.resolveVersions(version(1, first, second), null);
    assertNull(unscored.sections().getLast().rules().getFirst().weight());
    assertTrue(unscored.global().content().contains("\"weight\":null"));
  }

  @Test
  void nullAndZeroWeightsRemainUnscoredWithoutCutoffs() {
    var section = section(1, "inspection");
    var unscored = link("unscored", "Unscored", 0);
    unscored.getRule().setId(1L);
    unscored.getRule().setRuleType(RuleType.INSPECTION_POINT);
    unscored.setId(new ConfigSectionRuleId(1L, 1L));
    unscored.setScoreWeight(null);
    var zero = link("zero", "Zero", 1);
    zero.getRule().setId(2L);
    zero.getRule().setRuleType(RuleType.INSPECTION_POINT);
    zero.setId(new ConfigSectionRuleId(1L, 2L));
    zero.setScoreWeight(BigDecimal.ZERO);
    section.setRules(List.of(unscored, zero));

    var snapshot = resolver.resolveVersions(version(1, section), null);
    assertNull(snapshot.sections().getFirst().rules().getFirst().weight());
    assertEquals(BigDecimal.ZERO, snapshot.sections().getFirst().rules().getLast().weight());
    assertNull(snapshot.sections().getFirst().scrapCutoff());
    assertNull(snapshot.sections().getFirst().escalationCutoff());
  }

  @Test
  void mergeReplacesDuplicateWhileAppendKeepsBaseAndUpdatesOrder() {
    var base = section(1, "inspection");
    var override = section(2, "inspection");
    var original = link("same", "base", 1);
    var replacement = link("same", "override", 4);
    var added = link("new", "new", 2);
    original.setScoreWeight(BigDecimal.ONE);
    replacement.setScoreWeight(BigDecimal.TEN);
    base.setRules(List.of(original));
    override.setRules(List.of(replacement, added));
    override.setOverrideMode(OverrideModeType.MERGE);
    var merged = resolver.mergeRules(base, override);
    assertSame(replacement, merged.getRules().getFirst());
    assertEquals(BigDecimal.TEN, merged.getRules().getFirst().getScoreWeight());
    assertSame(added, merged.getRules().getLast());
    override.setOverrideMode(OverrideModeType.APPEND);
    var appended = resolver.mergeRules(base, override);
    assertSame(original.getRule(), appended.getRules().getFirst().getRule());
    assertEquals(BigDecimal.ONE, appended.getRules().getFirst().getScoreWeight());
    assertEquals(4, appended.getRules().getFirst().getSortOrder());
    assertEquals(1, original.getSortOrder());
    assertSame(added, appended.getRules().getLast());

    original.setScoreWeight(null);
    replacement.setScoreWeight(BigDecimal.ZERO);
    override.setOverrideMode(OverrideModeType.MERGE);
    assertEquals(BigDecimal.ZERO, resolver.mergeRules(base, override).getRules().getFirst().getScoreWeight());
    override.setOverrideMode(OverrideModeType.APPEND);
    assertNull(resolver.mergeRules(base, override).getRules().getFirst().getScoreWeight());
  }

  @Test
  void persistsSnapshotAndRejectsConflictingPayloadOrSchema() {
    var snapshot = resolver.resolveVersions(version(1, executableSection(1, "inspection")), null);
    when(resolver.payloads.insertIfAbsent(anyString(), anyString(), anyString())).thenAnswer(call -> {
      var payload = new ConfigurationPayload();
      payload.setPayload(call.getArgument(0));
      payload.setSchemaVersion(call.getArgument(1));
      payload.setChecksum(call.getArgument(2));
      return payload;
    });
    var payload = resolver.persist(snapshot);
    assertEquals(WorkflowSnapshotResolver.SNAPSHOT_SCHEMA, payload.getSchemaVersion());
    assertEquals(payload.getChecksum(), resolver.persist(snapshot).getChecksum());
    String originalJson = payload.getPayload();
    String originalChecksum = payload.getChecksum();
    when(resolver.payloads.insertIfAbsent(anyString(), anyString(), anyString())).thenReturn(payload);
    payload.setPayload("different");
    assertThrows(IllegalStateException.class, () -> resolver.persist(snapshot));
    payload.setPayload(originalJson);
    payload.setSchemaVersion("other");
    assertThrows(IllegalStateException.class, () -> resolver.persist(snapshot));
    payload.setSchemaVersion(WorkflowSnapshotResolver.SNAPSHOT_SCHEMA);
    payload.setChecksum("different");
    assertThrows(IllegalStateException.class, () -> resolver.persist(snapshot));
    payload.setChecksum(originalChecksum);
    assertSame(payload, resolver.persist(snapshot));
  }

  @Test
  void rejectsUnstableSourceIdentitiesAndOrdering() {
    var first = section(1, "first");
    var second = section(1, "second");
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(version(1, first, second), null));
    first.setSortOrder(null);
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(version(1, first), null));
    first.setSortOrder(0);
    var rule = link("a", "a", 0);
    first.setRules(List.of(rule));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(version(1, first), null));
    rule.getRule().setId(1L);
    rule.setId(new ConfigSectionRuleId(1L, 1L));
    rule.setSortOrder(null);
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(version(1, first), null));
    rule.setSortOrder(0);
    var duplicate = link("a", "other", 0);
    duplicate.getRule().setId(2L);
    duplicate.setId(new ConfigSectionRuleId(1L, 2L));
    first.setRules(List.of(rule, duplicate));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolveVersions(version(1, first), null));
  }

  @Test
  void capturesGovernanceDefinitionAndAuditInSource() {
    var section = executableSection(1, "inspection");
    var version = version(1, section);
    version.setChangeSummary("summary");
    version.getConfigurationSet().setDisplayName("set name");
    var audit = new Audit();
    audit.setCreatedAt(java.time.Instant.parse("2025-01-01T00:00:00Z"));
    section.getSectionDefinition().setAudit(audit);
    String content = resolver.resolveVersions(version, null).global().content();
    assertTrue(content.contains("set name"));
    assertTrue(content.contains("summary"));
    assertTrue(content.contains("2025-01-01T00:00:00Z"));
    assertTrue(content.contains("\"definition\""));
  }

  private static ConfigSectionRule link(String key, String name, int order) {
    var rule = new Rule();
    rule.setRuleKey(key);
    rule.setDisplayName(name);
    rule.setPhotoRequired(false);
    var link = new ConfigSectionRule();
    link.setRule(rule);
    link.setSortOrder(order);
    return link;
  }

  @Test
  void explicitSourcesResolveBothLayersWhileFamilySelectionIsUnavailable() throws Exception {
    var device = new DeviceType();
    var family = new DeviceFamily();
    var org = new Organization();
    device.setDeviceFamily(family);
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.resolve(device, org));
    var global = version(1, executableSection(1, "inspection"));
    var organization = version(2);
    global.getConfigurationSet().setDeviceFamily(family);
    organization.getConfigurationSet().setDeviceFamily(family);
    when(resolver.versions.findPublished(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(global));
    when(resolver.versions.findPublished(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(organization));
    var snapshot = resolver.resolveVersions(global, organization);
    assertEquals("1", snapshot.global().versionId());
    assertEquals("2", snapshot.organization().versionId());
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.resolve(device, org));
    verify(resolver.versions, times(2)).publishedForOrganization(device, org);
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void explicitSourceResolvesWhilePublicationSelectionIsUnavailable() throws Exception {
    var device = new DeviceType();
    var family = new DeviceFamily();
    var org = new Organization();
    device.setDeviceFamily(family);
    var familyVersion = version(1);
    familyVersion.getConfigurationSet().setDeviceFamily(family);
    familyVersion.setPublishedAt(Instant.parse("2025-03-01T00:00:00Z"));
    var older = version(2);
    older.getConfigurationSet().setDeviceType(device);
    older.setPublishedAt(Instant.parse("2025-01-01T00:00:00Z"));
    older.setVersionNumber(100);
    var newer = version(3, executableSection(3, "inspection"));
    newer.getConfigurationSet().setDeviceType(device);
    newer.setPublishedAt(Instant.parse("2025-02-01T00:00:00Z"));
    when(resolver.versions.findPublished(device, null, ConfigSetScopeType.GLOBAL))
        .thenReturn(List.of(familyVersion, newer, older));
    var snapshot = resolver.resolveVersions(newer, null);
    assertEquals("3", snapshot.global().versionId());
    assertNull(snapshot.organization());
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.resolve(device, org));
    verify(resolver.versions).publishedForOrganization(device, org);
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void selectionGateDoesNotInspectAmbiguousFamilySets() throws Exception {
    var device = new DeviceType();
    var family = new DeviceFamily();
    var org = new Organization();
    device.setDeviceFamily(family);
    var global = version(1, executableSection(1, "inspection"));
    global.getConfigurationSet().setDeviceType(device);
    var first = version(2);
    var second = version(3);
    first.getConfigurationSet().setDeviceFamily(family);
    second.getConfigurationSet().setDeviceFamily(family);
    first.setPublishedAt(Instant.parse("2025-01-01T00:00:00Z"));
    second.setPublishedAt(first.getPublishedAt());
    when(resolver.versions.findPublished(device, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(global));
    when(resolver.versions.findPublished(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(second, first));
    when(resolver.versions.publishedForOrganization(device, org)).thenReturn(List.of(second, first));
    var error = assertThrows(IllegalStateException.class, () -> resolver.resolve(device, org));
    assertEquals("Multiple published family configurations", error.getMessage());
    verify(resolver.versions).lockPublicationGate();
    verifyNoInteractions(resolver.payloads);
    assertNotNull(WorkflowSnapshotResolver.class.getMethod("resolve", DeviceType.class, Organization.class)
        .getAnnotation(jakarta.transaction.Transactional.class));
  }

  @Test
  void latestDraftExclusionDoesNotResurrectPublishedOrOlderDraftAndPinsApplicability() throws Exception {
    var device = new DeviceType();
    device.setId(42L);
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(false, 1L));
    var published = version(1, executableSection(1, "published"));
    var oldDraft = version(2, executableSection(2, "old"));
    var newDraft = version(3, executableSection(3, "new"));
    oldDraft.setConfigurationSet(published.getConfigurationSet());
    newDraft.setConfigurationSet(published.getConfigurationSet());
    oldDraft.setVersionNumber(2);
    newDraft.setVersionNumber(3);
    when(resolver.versions.findPublished(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(published));
    when(resolver.versions.findDrafts(device, org, ConfigSetScopeType.ORGANIZATION)).thenReturn(List.of(oldDraft, newDraft));
    assertEquals("3", resolver.preview(device, org).family().versionId());
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.resolve(device, org));
    verify(resolver.versions, times(2)).publishedForOrganization(device, org);
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void selectsFamilyAndTypeUnderPublicationGate() throws Exception {
    var device = new DeviceType();
    var family = new DeviceFamily();
    device.setDeviceFamily(family);
    var org = new Organization();
    var base = version(1, executableSection(1, "inspection"));
    base.getConfigurationSet().setDeviceFamily(family);
    base.setFamilyOnlyStart(false);
    var override = version(2, executableSection(2, "inspection"));
    override.getConfigurationSet().setDeviceType(device);
    when(resolver.versions.publishedForOrganization(device, org)).thenReturn(List.of(override, base));

    var snapshot = resolver.resolve(device, org);
    var json = resolver.objectMapper.valueToTree(snapshot);
    assertEquals("1", json.path("family").path("versionId").asText());
    assertEquals("2", json.path("type").path("versionId").asText());
    assertTrue(json.path("global").isMissingNode() || json.path("global").isNull());
    assertFalse(resolver.objectMapper.readTree(json.path("family").path("content").asText())
        .path("familyOnlyStart").asBoolean());
    assertEquals("section:2", snapshot.sections().getFirst().occurrenceId());
    var order = inOrder(resolver.versions);
    order.verify(resolver.versions).lockPublicationGate();
    order.verify(resolver.versions).publishedForOrganization(device, org);
    verifyNoMoreInteractions(resolver.versions);
  }

  @Test
  void selectsStandaloneTypeAndPermittedFamilyOnly() throws Exception {
    var device = new DeviceType();
    var family = new DeviceFamily();
    device.setDeviceFamily(family);
    var org = new Organization();
    var base = version(1, executableSection(1, "family"));
    base.getConfigurationSet().setDeviceFamily(family);
    var type = version(2, executableSection(2, "type"));
    type.getConfigurationSet().setDeviceType(device);
    type.setTypeUsesFamily(false);
    when(resolver.versions.publishedForOrganization(device, org))
        .thenReturn(List.of(base, type), List.of(base), List.of(type));

    var typeJson = resolver.objectMapper.valueToTree(resolver.resolve(device, org));
    assertTrue(typeJson.path("family").isMissingNode() || typeJson.path("family").isNull());
    assertEquals("2", typeJson.path("type").path("versionId").asText());
    var familyJson = resolver.objectMapper.valueToTree(resolver.resolve(device, org));
    assertEquals("1", familyJson.path("family").path("versionId").asText());
    assertTrue(familyJson.path("type").isMissingNode() || familyJson.path("type").isNull());
    assertEquals("2", resolver.objectMapper.valueToTree(resolver.resolve(device, org))
        .path("type").path("versionId").asText());
  }

  @Test
  void rejectsMissingRequiredFamilyAndDisabledFamilyOnly() {
    var device = new DeviceType();
    var org = new Organization();
    var family = version(1, executableSection(1, "family"));
    family.setFamilyOnlyStart(false);
    var type = version(2, executableSection(2, "type"));
    type.getConfigurationSet().setDeviceType(device);
    when(resolver.versions.publishedForOrganization(device, org))
        .thenReturn(List.of(type), List.of(family), List.of());
    for (int i = 0; i < 3; i++) {
      assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class,
          () -> resolver.resolve(device, org));
    }
    verify(resolver.versions, times(3)).lockPublicationGate();
    verify(resolver.versions, times(3)).publishedForOrganization(device, org);
    verifyNoMoreInteractions(resolver.versions);
  }

  private static ConfigurationVersion version(long id, ConfigurationSection... sections) {
    var version = new ConfigurationVersion();
    version.setId(id);
    version.setVersionNumber(1);
    version.setIntakePhotoRequired(false);
    version.setFinalPhotoRequired(false);
    var set = new ConfigurationSet();
    set.setId(id);
    version.setConfigurationSet(set);
    version.setConfigurationSections(List.of(sections));
    return version;
  }

  private static ConfigurationSection section(long id, String key) {
    var definition = new ConfigSectionDefinition();
    definition.setSectionKey(key);
    definition.setDisplayName(key);
    definition.setPhaseType(WorkflowPhaseType.INSPECTION);
    var section = new ConfigurationSection();
    section.setId(id);
    section.setSectionDefinition(definition);
    section.setOverrideMode(OverrideModeType.REPLACE);
    return section;
  }

  private static ConfigurationSection executableSection(long id, String key) {
    var section = section(id, key);
    var link = link("safety", "Safety", 0);
    link.getRule().setId(id);
    link.getRule().setRuleType(RuleType.SAFETY_GATE);
    link.getRule().setHazardousAnswer(WorkflowSnapshot.HazardousAnswer.YES);
    link.setId(new ConfigSectionRuleId(id, id));
    section.setRules(List.of(link));
    return section;
  }
}