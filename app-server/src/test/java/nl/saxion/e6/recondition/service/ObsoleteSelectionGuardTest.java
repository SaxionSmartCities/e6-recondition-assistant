package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.util.Optional;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.*;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import org.junit.jupiter.api.Test;

class ObsoleteSelectionGuardTest {
  @Test
  void impactRejectsEmptyFamilyAfterAuthorization() {
    var service = new PublicationImpactService();
    service.versions = mock(ConfigurationVersionDao.class);
    service.types = mock(DeviceTypeDao.class);
    service.authorization = mock(ConfigurationAuthorization.class);
    var set = new ConfigurationSet();
    set.setScopeType(ConfigSetScopeType.GLOBAL);
    set.setDeviceFamily(new DeviceFamily());
    var candidate = new ConfigurationVersion();
    candidate.setConfigurationSet(set);
    candidate.setStatus(ConfigVersionStateType.DRAFT);
    when(service.versions.find(1L)).thenReturn(Optional.of(candidate));
    org.junit.jupiter.api.Assertions.assertTrue(service.calculate(1L).availability().isEmpty());
    verify(service.authorization).authorize(ConfigSetScopeType.GLOBAL, null);
    verifyNoInteractions(service.types);
  }

  @Test
  void impactPreservesAuthorizationFailure() {
    var service = new PublicationImpactService();
    service.versions = mock(ConfigurationVersionDao.class);
    service.authorization = mock(ConfigurationAuthorization.class);
    var set = new ConfigurationSet();
    set.setScopeType(ConfigSetScopeType.GLOBAL);
    var candidate = new ConfigurationVersion();
    candidate.setConfigurationSet(set);
    when(service.versions.find(1L)).thenReturn(Optional.of(candidate));
    doThrow(new jakarta.ws.rs.ForbiddenException()).when(service.authorization)
        .authorize(ConfigSetScopeType.GLOBAL, null);
    assertThrows(jakarta.ws.rs.ForbiddenException.class, () -> service.calculate(1L));
  }
  @Test
  void resolverRejectsMissingSelectionAndPreviewBeforeWriting() {
    var resolver = new WorkflowSnapshotResolver();
    resolver.versions = mock(ConfigurationVersionDao.class);
    resolver.payloads = mock(ConfigurationPayloadDao.class);
    resolver.authorization = mock(ConfigurationAuthorization.class);
    var org = new Organization();
    org.setId(1L);
    when(resolver.authorization.access()).thenReturn(new ConfigurationAuthorization.Access(false, 1L));
    var type = new DeviceType();
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.resolve(type, org));
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.resolveAndPersist(type, org));
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.preview(type, org));
    assertThrows(nl.saxion.e6.recondition.exceptions.NotFoundException.class, () -> resolver.previewAndPersist(type, org));
    verify(resolver.versions, times(4)).lockPublicationGate();
    verify(resolver.versions, times(4)).publishedForOrganization(type, org);
    verifyNoInteractions(resolver.payloads);
  }

  @Test
  void validatorRejectsObsoleteImpactWithoutQueries() {
    var validator = new PublishedAssignmentValidator();
    validator.versions = mock(ConfigurationVersionDao.class);
    validator.types = mock(DeviceTypeDao.class);
    assertThrows(IllegalStateException.class, () -> validator.validateReplacement(new ConfigurationVersion()));
    assertThrows(IllegalStateException.class, () -> validator.validateFamilyChange(new DeviceType(), new DeviceFamily()));
    assertThrows(IllegalStateException.class, () -> validator.validateOverrideRemoval(new ConfigurationSet()));
    assertThrows(IllegalStateException.class, () -> PublishedAssignmentValidator.applies(new ConfigurationVersion(), new DeviceType()));
    verifyNoInteractions(validator.versions, validator.types);
  }

  @Test
  void daoRejectsObsoleteSelection() {
    var dao = new ConfigurationVersionDao();
    var type = new DeviceType();
    var family = new DeviceFamily();
    assertThrows(IllegalStateException.class, () -> dao.publishedForAssignment(type, family));
    assertThrows(IllegalStateException.class, () -> dao.findPublished(type, null, ConfigSetScopeType.GLOBAL));
    assertThrows(IllegalStateException.class, () -> dao.findDrafts(type, null, ConfigSetScopeType.GLOBAL));
    assertThrows(IllegalStateException.class, () -> dao.findEffective(type, null, ConfigSetScopeType.GLOBAL));
    assertThrows(IllegalStateException.class, () -> dao.findEffectiveForFamily(family, null, ConfigSetScopeType.GLOBAL));
  }
}
