package nl.saxion.e6.recondition.mapping;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.Rule;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import nl.saxion.e6.recondition.service.dto.EffectiveConfiguration;

/** Validates both authoring data before mapping and the resulting executable configuration. */
public final class WorkflowConfigValidator {
  private WorkflowConfigValidator() {}

  public static void validateSnapshot(EffectiveConfiguration snapshot) {
    if (snapshot == null) throw new IllegalArgumentException("Configuration required");
    var config = snapshot.workflowConfig();
    validateWorkflow(config);
    var sources = snapshot.sourceConfigurations();
    if (sources == null || sources.isEmpty()) throw new IllegalArgumentException("Sources required");
    var ids = new java.util.ArrayList<Long>();
    for (var source : sources) {
      if (source == null || source.versionId() == null || source.versionId() <= 0
          || source.versionNumber() == null || source.versionNumber() <= 0
          || source.setId() == null || source.setId() <= 0
          || source.displayName() == null || source.displayName().isBlank() || source.scope() == null
          || ids.contains(source.versionId())) throw new IllegalArgumentException("Invalid source");
      ids.add(source.versionId());
    }
    if (!ids.equals(config.sourceVersionIds())) throw new IllegalArgumentException("Source versions mismatch");
  }

  public static void validateMerged(ConfigurationVersion version) {
    if (version == null || (version.getId() != null && version.getId() <= 0)
        || version.getVersionNumber() == null || version.getVersionNumber() <= 0) throw new IllegalArgumentException("Invalid configuration version");
    key(version.getSchemaVersion());
    List<ConfigurationSection> sections = version.getConfigurationSections();
    if (sections == null || sections.isEmpty()) throw new IllegalArgumentException("Configuration must contain sections");
    Set<String> keys = new HashSet<>();
    Set<Integer> orders = new HashSet<>();
    for (var section : sections) {
      if (section == null || section.getSectionDefinition() == null) throw new IllegalArgumentException("Invalid section");
      var definition = section.getSectionDefinition();
      key(definition.getSectionKey());
      if (!keys.add(definition.getSectionKey())) throw new IllegalArgumentException("Duplicate section key");
      order(section.getSortOrder(), sections.size(), orders);
      if (definition.getRuleType() == null) throw new IllegalArgumentException("Missing section type");
      String type = definition.getRuleType().name();
      List<ConfigSectionRule> links = section.getRules();
      if (links == null || links.isEmpty()) throw new IllegalArgumentException("Section has no rules");
      Set<String> ruleKeys = new HashSet<>();
      Set<Integer> ruleOrders = new HashSet<>();
      for (var link : links) {
        if (link == null || link.getRule() == null) throw new IllegalArgumentException("Invalid rule");
        Rule rule = link.getRule();
        key(rule.getRuleKey());
        if (!ruleKeys.add(rule.getRuleKey())) throw new IllegalArgumentException("Duplicate rule key");
        order(link.getSortOrder(), links.size(), ruleOrders);
        if (rule.getRuleType() != null && !type.equals(rule.getRuleType().name())) throw new IllegalArgumentException("Rule type mismatch");
        settings(type, rule.getRiskAction(), rule.getFixable(), rule.getCorrectiveAction());
      }
    }
  }

  public static void validateWorkflow(WorkflowConfig config) {
    if (config == null || (config.configurationVersionId() != null && config.configurationVersionId() <= 0)
        || config.versionNumber() <= 0 || config.sections() == null || config.sections().isEmpty())
      throw new IllegalArgumentException("Invalid workflow");
    key(config.schemaVersion());
    if (config.sourceVersionIds() != null && config.sourceVersionIds().stream().anyMatch(id -> id == null || id <= 0))
      throw new IllegalArgumentException("Invalid source version");
    Set<String> keys = new HashSet<>();
    for (var section : config.sections()) {
      if (section == null) throw new IllegalArgumentException("Invalid section");
      key(section.sectionKey());
      if (!keys.add(section.sectionKey()) || section.ruleType() == null || !Set.of("SAFETY_GATE", "INSPECTION_POINT", "APPROVED_ACTION").contains(section.ruleType())
          || section.rules() == null || section.rules().isEmpty()) throw new IllegalArgumentException("Invalid section");
      Set<String> ruleKeys = new HashSet<>();
      for (var rule : section.rules()) {
        if (rule == null) throw new IllegalArgumentException("Invalid rule");
        key(rule.ruleKey());
        if (!ruleKeys.add(rule.ruleKey()) || !section.ruleType().equals(rule.ruleType()))
          throw new IllegalArgumentException("Invalid rule");
        settings(section.ruleType(), rule.riskAction(), rule.fixable(), rule.correctiveAction());
      }
    }
  }

  private static void settings(String type, String risk, Boolean fix, String action) {
    if ("SAFETY_GATE".equals(type) ? !"LOCK_JOB".equalsIgnoreCase(risk) || fix != null : risk != null)
      throw new IllegalArgumentException("Unsupported risk settings");
    if (action != null && (!"INSPECTION_POINT".equals(type) || !Boolean.TRUE.equals(fix) || action.isBlank()))
      throw new IllegalArgumentException("Invalid corrective action");
  }

  private static void key(String value) {
    if (value == null || value.isBlank()) throw new IllegalArgumentException("Key must not be blank");
  }

  private static void order(Integer value, int size, Set<Integer> seen) {
    if ((size > 1 && value == null) || !seen.add(value == null ? 0 : value))
      throw new IllegalArgumentException("Ambiguous ordering");
  }
}