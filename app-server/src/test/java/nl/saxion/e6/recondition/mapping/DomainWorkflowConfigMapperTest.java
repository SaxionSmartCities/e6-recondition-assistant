package nl.saxion.e6.recondition.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import nl.saxion.e6.recondition.domain.PhotoRequiredType;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.Rule;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSectionConfig;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class DomainWorkflowConfigMapperTest {
  private final DomainWorkflowConfigMapper mapper = Mappers.getMapper(DomainWorkflowConfigMapper.class);

  private ConfigurationVersion version() {
    Rule rule = new Rule();
    rule.setRuleKey("check");
    rule.setRuleType(RuleType.INSPECTION_POINT);
    ConfigSectionRule link = new ConfigSectionRule();
    link.setRule(rule);
    ConfigSectionDefinition definition = new ConfigSectionDefinition();
    definition.setSectionKey("inspection");
    definition.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.INSPECTION);
    ConfigurationSection section = new ConfigurationSection();
    section.setSectionDefinition(definition);
    section.setRequired(false);
    section.setRules(List.of(link));
    ConfigurationVersion version = new ConfigurationVersion();
    version.setVersionNumber(1);
    version.setSchemaVersion("1");
    version.setConfigurationSections(List.of(section));
    return version;
  }

  @Test
  void mapsOptionalSectionAsMandatoryWorkflowAndPreservesDefaults() {
    var version = version();
    var result = mapper.toWorkflowConfig(version);
    var section = result.sections().get(0);
    assertEquals("inspection", section.displayName());
    var rule = section.rules().get(0);
    assertEquals("check", rule.displayName());
    assertEquals("", rule.description());
    assertEquals(false, rule.lockJobOnUnacceptableOutcome());
    assertEquals(PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME, rule.photoRequired());
    version.getConfigurationSections().get(0).setRequired(true);
    assertEquals(result.sections(), mapper.toWorkflowConfig(version).sections());
  }

  @Test
  void pinsRuleSettingsIndependentlyOfLaterRuleChanges() throws Exception {
    var version = version();
    var source = version.getConfigurationSections().get(0).getRules().get(0).getRule();
    source.setFixable(true);
    source.setLockedOutcomeMessage("Original instructions");
    var pinned = mapper.toWorkflowConfig(version);
    var json = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(pinned);
    source.setRuleType(RuleType.SAFETY_GATE);
    source.setLockedOutcomeMessage("Changed instructions");
    var restored = new com.fasterxml.jackson.databind.ObjectMapper().readValue(json, WorkflowConfig.class);
    assertEquals(true, restored.sections().get(0).rules().get(0).fixable());
    assertEquals("INSPECTION_POINT", restored.sections().get(0).rules().get(0).ruleType());
    assertEquals("Original instructions", restored.sections().get(0).rules().get(0).lockedOutcomeMessage());
    assertEquals("Changed instructions", mapper.toWorkflowConfig(version).sections().get(0).rules().get(0).lockedOutcomeMessage());
    assertEquals("INSPECTION_POINT", pinned.sections().get(0).rules().get(0).ruleType());
    assertEquals("SAFETY_GATE", mapper.toWorkflowConfig(version).sections().get(0).rules().get(0).ruleType());
  }

  @Test
  void rejectsMalformedMergedRules() {
    var version = version();
    var rule = version.getConfigurationSections().get(0).getRules().get(0).getRule();
    rule.setCorrectiveAction("repair");
    assertThrows(IllegalArgumentException.class, () -> WorkflowConfigValidator.validateMerged(version));
    rule.setCorrectiveAction(null);
    rule.setRuleType(RuleType.SAFETY_GATE);
    assertThrows(IllegalArgumentException.class, () -> WorkflowConfigValidator.validateMerged(version));
    rule.setRuleType(RuleType.INSPECTION_POINT);
    rule.setRuleKey(" ");
    assertThrows(IllegalArgumentException.class, () -> WorkflowConfigValidator.validateMerged(version));
  }

  @Test
  void rejectsMalformedExecutableRules() {
    validateRule(new WorkflowRuleConfig("r", "INSPECTION_POINT", "r", "", true, null, null, null));
    assertThrows(IllegalArgumentException.class, () -> validateRule(new WorkflowRuleConfig("r", "INSPECTION_POINT", "r", "", null, null, "repair", null)));
    assertThrows(IllegalArgumentException.class, () -> validateRule(new WorkflowRuleConfig("r", "APPROVED_ACTION", "r", "", null, null, null, null)));
  }

  @Test
  void ordersSectionsAndRulesAndPreservesExecutionMetadata() {
    var version = version();
    var inspection = version.getConfigurationSections().get(0);
    inspection.setSortOrder(2);
    var first = inspection.getRules().get(0);
    first.setSortOrder(1);
    var repair = new Rule();
    repair.setRuleKey("repair");
    repair.setRuleType(RuleType.INSPECTION_POINT);
    repair.setFixable(true);
    repair.setCorrectiveAction("Repair");
    var repairLink = new ConfigSectionRule();
    repairLink.setRule(repair);
    repairLink.setSortOrder(2);
    inspection.setRules(List.of(repairLink, first));

    var safetyRule = new Rule();
    safetyRule.setRuleKey("safety");
    safetyRule.setRuleType(RuleType.SAFETY_GATE);
    safetyRule.setLockJobOnUnacceptableOutcome(true);
    var safetyLink = new ConfigSectionRule();
    safetyLink.setRule(safetyRule);
    var safetyDefinition = new ConfigSectionDefinition();
    safetyDefinition.setSectionKey("safety");
    safetyDefinition.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.SAFETY_CHECK);
    var safety = new ConfigurationSection();
    safety.setSectionDefinition(safetyDefinition);
    safety.setSortOrder(1);
    safety.setRules(List.of(safetyLink));
    version.setConfigurationSections(List.of(inspection, safety));

    var result = mapper.toWorkflowConfig(version);
    assertEquals(List.of("safety", "inspection"), result.sections().stream().map(WorkflowSectionConfig::sectionKey).toList());
    assertEquals(true, result.sections().get(0).rules().get(0).lockJobOnUnacceptableOutcome());
    assertEquals(List.of("check", "repair"), result.sections().get(1).rules().stream().map(WorkflowRuleConfig::ruleKey).toList());
    assertEquals("Repair", result.sections().get(1).rules().get(1).correctiveAction());
    assertEquals("repair", inspection.getRules().get(0).getRule().getRuleKey());

    safety.setSortOrder(2);
    assertThrows(IllegalArgumentException.class, () -> WorkflowConfigValidator.validateMerged(version));
    safety.setSortOrder(1);
    repairLink.setSortOrder(1);
    assertThrows(IllegalArgumentException.class, () -> WorkflowConfigValidator.validateMerged(version));
  }

  private void validateRule(WorkflowRuleConfig rule) {
    WorkflowConfigValidator.validateWorkflow(new WorkflowConfig(null, "1", List.of(
        new WorkflowSectionConfig("section", "section", "INSPECTION_POINT", List.of(rule)))));
  }
}
