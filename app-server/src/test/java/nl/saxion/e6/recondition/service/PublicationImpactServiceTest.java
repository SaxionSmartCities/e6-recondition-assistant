package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.*;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import org.junit.jupiter.api.Test;

class PublicationImpactServiceTest {
  @Test
  void effectiveFamilySelectionFollowsTypeAndFamilySettings() {
    var family = new ConfigurationVersion();
    var type = new ConfigurationVersion();
    family.setFamilyOnlyStart(false);
    type.setTypeUsesFamily(false);
    assertTrue(WorkflowSnapshotResolver.effectiveSelection(
        new WorkflowSnapshotResolver.Selection(List.of(family), List.of(type))).families().isEmpty());
    assertTrue(WorkflowSnapshotResolver.effectiveSelection(
        new WorkflowSnapshotResolver.Selection(List.of(family), List.of())).families().isEmpty());
    family.setFamilyOnlyStart(true);
    assertEquals(List.of(family), WorkflowSnapshotResolver.effectiveSelection(
        new WorkflowSnapshotResolver.Selection(List.of(family), List.of())).families());
    type.setTypeUsesFamily(true);
    assertEquals(List.of(family), WorkflowSnapshotResolver.effectiveSelection(
        new WorkflowSnapshotResolver.Selection(List.of(family), List.of(type))).families());
    assertEquals(List.of(type), WorkflowSnapshotResolver.effectiveSelection(
        new WorkflowSnapshotResolver.Selection(List.of(), List.of(type))).types());
  }
  @Test
  void fingerprintBindsAvailabilityAndReviewedState() {
    var a = new PublicationImpactService.Report(1L, 2, List.of(), List.of(), List.of(),
        List.of(new PublicationImpactService.Availability(1L, 2L, true)), List.of("1:3:0"));
    var b = new PublicationImpactService.Report(1L, 2, List.of(), List.of(), List.of(),
        List.of(new PublicationImpactService.Availability(1L, 2L, false)), List.of("1:3:0"));
    var c = new PublicationImpactService.Report(1L, 2, List.of(), List.of(), List.of(),
        a.availability(), List.of("1:3:1"));
    assertNotEquals(a.fingerprint(), b.fingerprint());
    assertNotEquals(a.fingerprint(), c.fingerprint());
  }

  @Test
  void localMissingFamilyIsReportedAsUnavailable() {
    var service = new PublicationImpactService();
    service.versions = mock(ConfigurationVersionDao.class);
    service.types = mock(DeviceTypeDao.class);
    service.authorization = mock(ConfigurationAuthorization.class);
    service.resolver = new WorkflowSnapshotResolver();
    var org = new Organization(); org.setId(2L);
    var type = new DeviceType(); type.setId(1L);
    var set = new ConfigurationSet(); set.setId(3L); set.setOrganization(org);
    set.setScopeType(ConfigSetScopeType.ORGANIZATION); set.setDeviceType(type);
    var candidate = new ConfigurationVersion(); candidate.setId(4L); candidate.setConfigurationSet(set);
    candidate.setStatus(ConfigVersionStateType.DRAFT); candidate.setTypeUsesFamily(true);
    when(service.versions.find(4L)).thenReturn(Optional.of(candidate));
    var report = service.calculate(4L);
    assertEquals(List.of(new PublicationImpactService.Availability(1L, 2L, false)), report.availability());
    assertEquals(List.of(new PublicationImpactService.Context(1L, 2L)), report.newlyUnavailable());
    assertEquals(PublicationImpactService.Layer.TYPE, report.changes().getFirst().layer());
    verify(service.versions).lockPublicationGate();
  }

  @Test
  void globalExampleHasNoOrganizationImpact() {
    var service = new PublicationImpactService();
    service.versions = mock(ConfigurationVersionDao.class);
    service.types = mock(DeviceTypeDao.class);
    service.authorization = mock(ConfigurationAuthorization.class);
    var set = new ConfigurationSet(); set.setId(3L); set.setScopeType(ConfigSetScopeType.GLOBAL);
    var candidate = new ConfigurationVersion(); candidate.setId(4L); candidate.setConfigurationSet(set);
    candidate.setStatus(ConfigVersionStateType.DRAFT);
    when(service.versions.find(4L)).thenReturn(Optional.of(candidate));
    var report = service.calculate(4L);
    assertTrue(report.availability().isEmpty());
    assertTrue(report.changes().isEmpty());
    verifyNoInteractions(service.types);
  }
}
