package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Set;
import nl.saxion.e6.recondition.domain.ApplicabilityModeType;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import org.junit.jupiter.api.Test;

class PublishedAssignmentValidatorTest {
  private final PublishedAssignmentValidator validator = new PublishedAssignmentValidator();
  private final DeviceFamily family = family(1);
  private final DeviceType type = type(10, family);

  PublishedAssignmentValidatorTest() {
    validator.versions = mock(ConfigurationVersionDao.class);
    validator.types = mock(DeviceTypeDao.class);
    when(validator.types.findByFamily(family)).thenReturn(List.of(type));
  }

  @Test
  void replacementRemovesOldVersionBeforeFilteringAndSupportsRemovalFirstTransfer() {
    var old = familyVersion(1, family, null);
    var other = familyVersion(2, family, null);
    var replacement = familyVersion(1, family, null);
    replacement.setApplicabilityMode(ApplicabilityModeType.ONLY_INCLUDED);
    when(validator.versions.publishedForAssignment(type, family)).thenReturn(List.of(old, other));
    assertDoesNotThrow(() -> validator.validateReplacement(replacement));
    replacement.setApplicabilityDeviceTypes(Set.of(type));
    var error = assertThrows(IllegalStateException.class, () -> validator.validateReplacement(replacement));
    assertTrue(error.getMessage().contains("10"));
    assertTrue(error.getMessage().contains("[1, 2]"));
    assertTrue(error.getMessage().contains("GLOBAL"));
    other.setApplicabilityMode(ApplicabilityModeType.ONLY_INCLUDED);
    assertDoesNotThrow(() -> validator.validateReplacement(replacement));
  }

  @Test
  void nullAndAllExceptHonorListsAndOnlyIncludedAllowsGaps() {
    var first = familyVersion(1, family, null);
    var second = familyVersion(2, family, null);
    when(validator.versions.publishedForAssignment(type, family)).thenReturn(List.of(first));
    assertThrows(IllegalStateException.class, () -> validator.validateReplacement(second));
    second.setApplicabilityDeviceTypes(Set.of(type));
    assertDoesNotThrow(() -> validator.validateReplacement(second));
    second.setApplicabilityMode(ApplicabilityModeType.ALL_EXCEPT);
    assertDoesNotThrow(() -> validator.validateReplacement(second));
    second.setApplicabilityMode(ApplicabilityModeType.ONLY_INCLUDED);
    assertThrows(IllegalStateException.class, () -> validator.validateReplacement(second));
    second.setApplicabilityDeviceTypes(Set.of());
    first.setApplicabilityDeviceTypes(Set.of(type));
    assertDoesNotThrow(() -> validator.validateReplacement(second));
  }

  @Test
  void layersOverridesAndDistinctSetIdentitiesAreIndependent() {
    var one = familyVersion(1, family, null);
    var duplicate = familyVersion(1, family, null);
    var orgOne = familyVersion(2, family, 7L);
    var orgTwo = familyVersion(3, family, 8L);
    when(validator.versions.publishedForAssignment(type, family)).thenReturn(List.of(one, duplicate, orgOne, orgTwo));
    assertDoesNotThrow(() -> validator.validateFamilyChange(type, family));
    var conflict = familyVersion(4, family, 7L);
    var override = typeVersion(5, type, 7L);
    when(validator.versions.publishedForAssignment(type, family)).thenReturn(List.of(one, orgOne, conflict, override));
    assertDoesNotThrow(() -> validator.validateFamilyChange(type, family));
    var error = assertThrows(IllegalStateException.class, () -> validator.validateOverrideRemoval(override.getConfigurationSet()));
    assertTrue(error.getMessage().contains("organization 7"));
    assertTrue(error.getMessage().contains("[2, 4]"));
    assertDoesNotThrow(() -> validator.validateReplacement(override));
  }

  @Test
  void familyChangeUsesHypotheticalFamilyWithoutMutatingType() {
    var target = family(2);
    var one = familyVersion(1, target, null);
    var two = familyVersion(2, target, null);
    when(validator.versions.publishedForAssignment(type, target)).thenReturn(List.of(one, two));
    assertThrows(IllegalStateException.class, () -> validator.validateFamilyChange(type, target));
    assertSame(family, type.getDeviceFamily());
    two.setApplicabilityMode(ApplicabilityModeType.ONLY_INCLUDED);
    assertDoesNotThrow(() -> validator.validateFamilyChange(type, target));
    verify(validator.versions, never()).lockPublicationGate();
  }

  private static DeviceFamily family(long id) {
    var family = new DeviceFamily();
    family.setId(id);
    return family;
  }

  private static DeviceType type(long id, DeviceFamily family) {
    var type = new DeviceType();
    type.setId(id);
    type.setDisplayName("type");
    type.setDeviceFamily(family);
    return type;
  }

  private static ConfigurationVersion familyVersion(long id, DeviceFamily family, Long organizationId) {
    var version = version(id, organizationId);
    version.getConfigurationSet().setDeviceFamily(family);
    return version;
  }

  private static ConfigurationVersion typeVersion(long id, DeviceType type, Long organizationId) {
    var version = version(id, organizationId);
    version.getConfigurationSet().setDeviceType(type);
    return version;
  }

  private static ConfigurationVersion version(long id, Long organizationId) {
    var set = new ConfigurationSet();
    set.setId(id);
    set.setScopeType(organizationId == null ? ConfigSetScopeType.GLOBAL : ConfigSetScopeType.ORGANIZATION);
    if (organizationId != null) {
      var organization = new Organization();
      organization.setId(organizationId);
      set.setOrganization(organization);
    }
    var version = new ConfigurationVersion();
    version.setConfigurationSet(set);
    return version;
  }
}