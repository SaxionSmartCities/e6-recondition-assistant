package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import org.junit.jupiter.api.Test;

class PublicationImpactServiceTest {
  private final PublicationImpactService service = new PublicationImpactService();
  private final DeviceFamily family = new DeviceFamily();
  private final DeviceType type = new DeviceType();
  private final Organization org1 = org(1);
  private final Organization org2 = org(2);

  PublicationImpactServiceTest() {
    family.setId(1L);
    type.setId(1L);
    type.setDeviceFamily(family);
    service.versions = mock(ConfigurationVersionDao.class);
    service.types = mock(DeviceTypeDao.class);
    service.organizations = mock(OrganizationDao.class);
    service.authorization = mock(ConfigurationAuthorization.class);
    when(service.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(true, null));
    when(service.types.findByFamily(family)).thenReturn(List.of(type));
    when(service.organizations.listAll()).thenReturn(List.of(org2, org1));
  }

  @Test
  void fingerprintBindsCandidateRevisionAndReportContents() {
    var report = new PublicationImpactService.Report(1L, 2, List.of(), List.of(), List.of());
    var equivalent = new PublicationImpactService.Report(1L, 2, List.of(), List.of(), List.of());
    var revised = new PublicationImpactService.Report(1L, 3, List.of(), List.of(), List.of());
    var otherCandidate = new PublicationImpactService.Report(2L, 2, List.of(), List.of(), List.of());
    var changed = new PublicationImpactService.Report(1L, 2, List.of(),
        List.of(new PublicationImpactService.Context(1L, 1L)), List.of());
    assertEquals(report.fingerprint(), equivalent.fingerprint());
    assertNotEquals(report.fingerprint(), revised.fingerprint());
    assertNotEquals(report.fingerprint(), otherCandidate.fingerprint());
    assertNotEquals(report.fingerprint(), changed.fingerprint());
  }

  @Test
  void fingerprintBindsAssignmentsConflictsAndNullableOrganization() {
    var before = new PublicationImpactService.Assignment(1L, 2L, List.of());
    var after = new PublicationImpactService.Assignment(null, null, List.of(3L, 4L));
    var change = new PublicationImpactService.LayerChange(5L, ConfigSetScopeType.GLOBAL,
        null, before, after, false);
    var conflict = new PublicationImpactService.Conflict(5L, ConfigSetScopeType.GLOBAL,
        null, List.of(3L, 4L));
    var report = new PublicationImpactService.Report(7L, 1, List.of(change), List.of(), List.of(conflict));
    var changedAssignment = new PublicationImpactService.LayerChange(5L, ConfigSetScopeType.GLOBAL,
        null, new PublicationImpactService.Assignment(1L, 8L, List.of()), after, false);
    var changedConflict = new PublicationImpactService.Conflict(5L, ConfigSetScopeType.GLOBAL,
        null, List.of(3L, 9L));
    var changedOrganization = new PublicationImpactService.LayerChange(5L, ConfigSetScopeType.GLOBAL,
        0L, before, after, false);
    assertNotEquals(report.fingerprint(), new PublicationImpactService.Report(7L, 1,
        List.of(changedAssignment), List.of(), List.of(conflict)).fingerprint());
    assertNotEquals(report.fingerprint(), new PublicationImpactService.Report(7L, 1,
        List.of(change), List.of(), List.of(changedConflict)).fingerprint());
    assertNotEquals(report.fingerprint(), new PublicationImpactService.Report(7L, 1,
        List.of(changedOrganization), List.of(), List.of(conflict)).fingerprint());
  }

  @Test
  void familyImpactFailsClosedWithoutChangingDraft() {
    var old = version(1, 1, null);
    var candidate = version(1, 2, null);
    var local = version(3, 3, org1);
    prepare(candidate, List.of(old, local));
    assertEquals("Publication impact is temporarily unavailable",
        assertThrows(IllegalStateException.class, () -> service.calculate(2L)).getMessage());
    assertEquals(ConfigVersionStateType.DRAFT, candidate.getStatus());
    assertNull(candidate.getPublishedAt());
    verify(service.authorization).authorize(ConfigSetScopeType.GLOBAL, null);
    verify(service.versions, never()).publishedForAssignment(any(), any());
    verify(service.versions, never()).save(any());
    verify(service.versions, never()).flush();
    verify(service.types, never()).findByFamily(any());
    verify(service.organizations, never()).listAll();
  }

  @Test
  void familyImpactFailsClosedEvenWithTypeOverride() {
    var old = version(1, 1, null);
    var candidate = version(2, 2, null);
    prepare(candidate, List.of(old));
    assertThrows(IllegalStateException.class, () -> service.calculate(2L));
    var override = version(4, 4, null);
    override.getConfigurationSet().setDeviceFamily(null);
    override.getConfigurationSet().setDeviceType(type);
    when(service.versions.publishedForAssignment(type, family)).thenReturn(List.of(old, override));
    assertThrows(IllegalStateException.class, () -> service.calculate(2L));
  }

  @Test
  void organizationImpactFailsClosedAndAuthorizationIsCheckedBeforeQueries() {
    var old = version(1, 1, org1);
    var candidate = version(1, 2, org1);
    prepare(candidate, List.of(old, version(3, 3, org2)));
    when(service.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(false, 1L));
    assertThrows(IllegalStateException.class, () -> service.calculate(2L));
    verify(service.organizations, never()).listAll();
    doThrow(new ForbiddenException()).when(service.authorization).authorize(ConfigSetScopeType.ORGANIZATION, 1L);
    clearInvocations(service.versions);
    assertThrows(ForbiddenException.class, () -> service.calculate(2L));
    verify(service.versions, never()).publishedForAssignment(any(), any());
  }

  @Test
  void typeReplacementAndFamilyFallbackFailClosedBeforeAssignmentQueries() {
    var candidate = version(4, 2, org1);
    candidate.getConfigurationSet().setDeviceFamily(null);
    candidate.getConfigurationSet().setDeviceType(type);
    prepare(candidate, List.of());
    assertThrows(IllegalStateException.class, () -> service.calculate(2L));
    var fallback = version(5, 5, org1);
    when(service.versions.publishedForAssignment(type, family)).thenReturn(List.of(fallback));
    assertThrows(IllegalStateException.class, () -> service.calculate(2L));
    assertEquals(ConfigVersionStateType.DRAFT, candidate.getStatus());
    verify(service.versions, never()).publishedForAssignment(any(), any());
    verify(service.versions, never()).save(any());
  }

  @Test
  void reportAndNestedListsAreDefensiveAndUnmodifiable() {
    var ids = new ArrayList<>(List.of(1L, 2L));
    var assignment = new PublicationImpactService.Assignment(null, null, ids);
    var conflict = new PublicationImpactService.Conflict(1L, ConfigSetScopeType.GLOBAL, null, ids);
    var change = new PublicationImpactService.LayerChange(1L, ConfigSetScopeType.GLOBAL,
        null, assignment, assignment, false);
    var changes = new ArrayList<>(List.of(change));
    var contexts = new ArrayList<>(List.of(new PublicationImpactService.Context(1L, 2L)));
    var conflicts = new ArrayList<>(List.of(conflict));
    var report = new PublicationImpactService.Report(7L, 0, changes, contexts, conflicts);
    var fingerprint = report.fingerprint();
    ids.clear();
    changes.clear();
    contexts.clear();
    conflicts.clear();
    assertEquals(List.of(1L, 2L), assignment.conflictingSetIds());
    assertEquals(List.of(1L, 2L), conflict.setIds());
    assertEquals(List.of(change), report.changes());
    assertEquals(1, report.newlyUnavailable().size());
    assertEquals(List.of(conflict), report.conflicts());
    assertEquals(fingerprint, report.fingerprint());
    assertThrows(UnsupportedOperationException.class, () -> assignment.conflictingSetIds().clear());
    assertThrows(UnsupportedOperationException.class, () -> conflict.setIds().clear());
    assertThrows(UnsupportedOperationException.class, () -> report.changes().clear());
    assertThrows(UnsupportedOperationException.class, () -> report.newlyUnavailable().clear());
    assertThrows(UnsupportedOperationException.class, () -> report.conflicts().clear());
  }

  private void prepare(ConfigurationVersion candidate, List<ConfigurationVersion> published) {
    when(service.versions.find(candidate.getId())).thenReturn(Optional.of(candidate));
    when(service.versions.publishedForAssignment(type, family)).thenReturn(published);
  }

  private ConfigurationVersion version(long setId, long id, Organization owner) {
    var set = new ConfigurationSet();
    set.setId(setId);
    set.setDeviceFamily(family);
    set.setOrganization(owner);
    set.setScopeType(owner == null ? ConfigSetScopeType.GLOBAL : ConfigSetScopeType.ORGANIZATION);
    var version = new ConfigurationVersion();
    version.setId(id);
    version.setConfigurationSet(set);
    version.setStatus(ConfigVersionStateType.DRAFT);
    return version;
  }

  private static Organization org(long id) {
    var org = new Organization();
    org.setId(id);
    return org;
  }
}