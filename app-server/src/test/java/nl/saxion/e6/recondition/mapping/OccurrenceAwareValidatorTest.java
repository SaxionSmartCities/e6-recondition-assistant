package nl.saxion.e6.recondition.mapping;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.Rule;
import org.junit.jupiter.api.Test;

class OccurrenceAwareValidatorTest {
  @Test
  void rejectsRepeatedDefinitionsAndAcceptsEmptySectionsAndMixedRuleTypes() {
    var version = mock(ConfigurationVersion.class);
    when(version.getId()).thenReturn(1L);
    when(version.getVersionNumber()).thenReturn(1);
    when(version.getSchemaVersion()).thenReturn("1.0.0");
    var definition = mock(ConfigSectionDefinition.class);
    when(definition.getSectionKey()).thenReturn("inspection");
    when(definition.getPhaseType()).thenReturn(WorkflowPhaseType.INSPECTION);
    var first = mock(ConfigurationSection.class);
    var second = mock(ConfigurationSection.class);
    when(first.getSectionDefinition()).thenReturn(definition);
    when(second.getSectionDefinition()).thenReturn(definition);
    when(first.getSortOrder()).thenReturn(0);
    when(second.getSortOrder()).thenReturn(1);
    var safety = rule("safety", RuleType.SAFETY_GATE, 0);
    var inspection = rule("inspect", RuleType.INSPECTION_POINT, 1);
    when(first.getRules()).thenReturn(List.of(safety, inspection));
    when(second.getRules()).thenReturn(List.of());
    when(version.getConfigurationSections()).thenReturn(List.of(first, second));
    assertThrows(IllegalArgumentException.class,
        () -> WorkflowConfigValidator.validateOccurrenceAware(version));
    var otherDefinition = mock(ConfigSectionDefinition.class);
    when(otherDefinition.getSectionKey()).thenReturn("action");
    when(otherDefinition.getPhaseType()).thenReturn(WorkflowPhaseType.ACTION);
    when(second.getSectionDefinition()).thenReturn(otherDefinition);
    assertDoesNotThrow(() -> WorkflowConfigValidator.validateOccurrenceAware(version));
    when(second.getSortOrder()).thenReturn(0);
    assertThrows(IllegalArgumentException.class,
        () -> WorkflowConfigValidator.validateOccurrenceAware(version));
  }

  private ConfigSectionRule rule(String key, RuleType type, int order) {
    var link = mock(ConfigSectionRule.class);
    var rule = mock(Rule.class);
    when(link.getRule()).thenReturn(rule);
    when(link.getSortOrder()).thenReturn(order);
    when(rule.getRuleKey()).thenReturn(key);
    when(rule.getRuleType()).thenReturn(type);
    return link;
  }
}