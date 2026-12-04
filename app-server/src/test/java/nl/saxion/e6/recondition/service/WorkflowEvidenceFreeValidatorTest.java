package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import nl.saxion.e6.recondition.domain.PhotoRequiredType;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.Rule;
import org.junit.jupiter.api.Test;

class WorkflowEvidenceFreeValidatorTest {
  @Test
  void checksOrganizationWithoutGlobal() {
    var org = new ConfigurationVersion();
    org.setIntakePhotoRequired(false);
    org.setFinalPhotoRequired(false);
    assertDoesNotThrow(() -> WorkflowEvidenceFreeValidator.requireEvidenceFree(null, org, List.of()));
    org.setIntakePhotoRequired(null);
    assertThrows(IllegalArgumentException.class,
        () -> WorkflowEvidenceFreeValidator.requireEvidenceFree(null, org, List.of()));
  }

  @Test
  void checksEffectiveConfigurationAndEveryRule() {
    var global = new ConfigurationVersion();
    global.setIntakePhotoRequired(false);
    global.setFinalPhotoRequired(false);
    var org = new ConfigurationVersion();
    org.setIntakePhotoRequired(false);
    org.setFinalPhotoRequired(false);
    var section = mock(ConfigurationSection.class);
    var link = mock(ConfigSectionRule.class);
    var rule = mock(Rule.class);
    when(section.getRules()).thenReturn(List.of(link));
    when(link.getRule()).thenReturn(rule);
    when(rule.getPhotoRequired()).thenReturn(PhotoRequiredType.NO);
    assertDoesNotThrow(() -> WorkflowEvidenceFreeValidator.requireEvidenceFree(global, org, List.of(section)));
    org.setFinalPhotoRequired(true);
    assertThrows(IllegalArgumentException.class,
        () -> WorkflowEvidenceFreeValidator.requireEvidenceFree(global, org, List.of(section)));
    org.setFinalPhotoRequired(false);
    global.setIntakePhotoRequired(null);
    assertThrows(IllegalArgumentException.class,
        () -> WorkflowEvidenceFreeValidator.requireEvidenceFree(global, org, List.of(section)));
    org.setIntakePhotoRequired(false);
    assertThrows(IllegalArgumentException.class,
        () -> WorkflowEvidenceFreeValidator.requireEvidenceFree(global, org, List.of(section)));
    global.setIntakePhotoRequired(false);
    when(rule.getPhotoRequired()).thenReturn(PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME);
    assertThrows(IllegalArgumentException.class,
        () -> WorkflowEvidenceFreeValidator.requireEvidenceFree(global, org, List.of(section)));
    when(rule.getPhotoRequired()).thenReturn(null);
    assertThrows(IllegalArgumentException.class,
        () -> WorkflowEvidenceFreeValidator.requireEvidenceFree(global, org, List.of(section)));
  }
}