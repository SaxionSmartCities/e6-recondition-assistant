package nl.saxion.e6.recondition.mapping;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import nl.saxion.e6.recondition.api.v1.model.ConfigSectionDefinition;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSection;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import nl.saxion.e6.recondition.api.v1.model.CreateSectionRequest;
import nl.saxion.e6.recondition.api.v1.model.Rule;
import nl.saxion.e6.recondition.api.v1.model.SectionWriteResponse;
import nl.saxion.e6.recondition.api.v1.model.UpdateSectionRequest;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSectionConfig;
import nl.saxion.e6.recondition.service.dto.SectionWriteRequest;
import nl.saxion.e6.recondition.service.dto.SectionWriteResult;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Maps an API configuration snapshot to the validated execution configuration. */
@Mapper
public interface WorkflowConfigMapper {
  default WorkflowConfig toWorkflowConfig(ConfigurationVersion version) {
    if (version == null) return null;
    if (version.getId() != null && version.getId() <= 0)
      throw new IllegalArgumentException("Configuration version ID must be positive");
    if (version.getVersionNumber() == null || version.getVersionNumber() <= 0)
      throw new IllegalArgumentException("Configuration version number must be positive");
    requireKey(version.getSchemaVersion(), "Schema version");
    List<Long> sourceIds = new ArrayList<>();
    if (version.getSourceConfigurations() != null) {
      for (ConfigurationVersion source : version.getSourceConfigurations()) {
        if (source == null || source.getId() == null || source.getId() <= 0)
          throw new IllegalArgumentException("Source configuration version ID must be positive");
        sourceIds.add(source.getId());
      }
    }
    List<ConfigurationSection> input = version.getConfigurationSections();
    if (input == null || input.isEmpty())
      throw new IllegalArgumentException("Configuration must contain at least one section");
    List<WorkflowSectionConfig> sections = new ArrayList<>();
    Set<String> keys = new HashSet<>();
    Set<Integer> orders = new HashSet<>();
    for (ConfigurationSection section : input) {
      if (section == null) throw new IllegalArgumentException("Section must not be null");
      ConfigSectionDefinition definition = section.getSectionDefinition();
      if (definition == null) throw new IllegalArgumentException("Section definition is required");
      String key = definition.getSectionKey();
      requireKey(key, "Section key");
      if (!keys.add(key)) throw new IllegalArgumentException("Duplicate section key: " + key);
      if (input.size() > 1 && section.getSortOrder() == null)
        throw new IllegalArgumentException("Section sort order is required");
      int order = section.getSortOrder() == null ? 0 : section.getSortOrder();
      if (!orders.add(order)) throw new IllegalArgumentException("Duplicate section sort order: " + order);
      if (Boolean.FALSE.equals(section.getRequired()))
        throw new IllegalArgumentException("Optional section is unsupported: " + key);
      String type = definition.getRuleType() == null ? "" : definition.getRuleType().toString();
      if (!Set.of("SAFETY_GATE", "INSPECTION_POINT", "APPROVED_ACTION").contains(type))
        throw new IllegalArgumentException("Unsupported rule type: " + type);
      List<Rule> inputRules = section.getRules();
      if (inputRules == null || inputRules.isEmpty())
        throw new IllegalArgumentException("Section has no rules: " + key);
      List<Rule> sorted = new ArrayList<>(inputRules);
      Set<String> ruleKeys = new HashSet<>();
      Set<Integer> ruleOrders = new HashSet<>();
      for (Rule rule : sorted) {
        if (rule == null) throw new IllegalArgumentException("Rule must not be null");
        requireKey(rule.getRuleKey(), "Rule key");
        if (!ruleKeys.add(rule.getRuleKey()))
          throw new IllegalArgumentException("Duplicate rule key: " + rule.getRuleKey());
        if (sorted.size() > 1 && (rule.getSortOrder() == null || !ruleOrders.add(rule.getSortOrder())))
          throw new IllegalArgumentException("Rules must have distinct sort orders: " + rule.getRuleKey());
      }
      sorted.sort(Comparator.comparingInt(rule -> rule.getSortOrder() == null ? 0 : rule.getSortOrder()));
      List<WorkflowRuleConfig> rules = new ArrayList<>();
      for (Rule rule : sorted) rules.add(mapRule(rule, type));
      sections.add(new WorkflowSectionConfig(key,
          definition.getDisplayName() == null ? key : definition.getDisplayName(),
          type, true, order, List.copyOf(rules)));
    }
    sections.sort(Comparator.comparingInt(WorkflowSectionConfig::sortOrder));
    return new WorkflowConfig(version.getId(), version.getVersionNumber(), version.getSchemaVersion(),
        List.copyOf(sections), List.copyOf(sourceIds));
  }

  private static WorkflowRuleConfig mapRule(Rule rule, String sectionType) {
    String key = rule.getRuleKey();
    String type = rule.getRuleType() == null ? sectionType : rule.getRuleType().toString();
    if (!sectionType.equals(type)) throw new IllegalArgumentException("Rule type mismatch: " + key);
    Map<String, Object> metadata = new HashMap<>();
    if (rule.getRiskAction() != null) metadata.put("risk_action", rule.getRiskAction());
    if (rule.getFixable() != null) metadata.put("fixable", rule.getFixable());
    if (rule.getCorrectiveAction() != null) metadata.put("corrective_action", rule.getCorrectiveAction());
    if (rule.getPhotoRequired() != null) metadata.put("photo_required", rule.getPhotoRequired().name());
    if ("SAFETY_GATE".equals(type)) {
      if (!"LOCK_JOB".equalsIgnoreCase(rule.getRiskAction()))
        throw new IllegalArgumentException("Safety rule requires risk_action LOCK_JOB: " + key);
      if (rule.getFixable() != null) throw new IllegalArgumentException("fixable is unsupported: " + key);
    } else if (rule.getRiskAction() != null) {
      throw new IllegalArgumentException("risk_action is unsupported: " + key);
    }
    if (rule.getCorrectiveAction() != null
        && (!"INSPECTION_POINT".equals(type) || !Boolean.TRUE.equals(rule.getFixable())
            || rule.getCorrectiveAction().isBlank()))
      throw new IllegalArgumentException("corrective_action requires a fixable inspection rule: " + key);
    return new WorkflowRuleConfig(key, type,
        rule.getDisplayName() == null ? key : rule.getDisplayName(),
        rule.getDescription() == null ? "" : rule.getDescription(), Map.copyOf(metadata));
  }

  private static void requireKey(String value, String name) {
    if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " must not be blank");
  }

  @Mapper
  interface SectionWriteMapper {
      @Mapping(target = "recordVersion", ignore = true)
      SectionWriteRequest map(CreateSectionRequest source);

      SectionWriteRequest map(UpdateSectionRequest source);

      SectionWriteResponse map(SectionWriteResult source);
  }
}