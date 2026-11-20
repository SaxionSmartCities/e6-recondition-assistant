package nl.saxion.e6.reconditioner.workflow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.api.v1.model.ConfigSectionDefinition;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSection;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import nl.saxion.e6.recondition.api.v1.model.Rule;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

/**
 * Mapper interface for translating OpenAPI ConfigurationVersion models into Temporal workflow records.
 */
@Mapper(componentModel = "jakarta-cdi")
public interface WorkflowConfigMapper {

  /**
   * Maps OpenAPI ConfigurationVersion to WorkflowConfig record.
   *
   * @param apiModel The OpenAPI ConfigurationVersion DTO
   * @return Structured WorkflowConfig domain record
   */
  @Mapping(target = "configurationVersionId", source = "id", defaultExpression = "java(1L)")
  @Mapping(target = "versionNumber", source = "versionNumber", defaultExpression = "java(1)")
  @Mapping(target = "schemaVersion", source = "schemaVersion", defaultExpression = "java(\"1.0.0\")")
  @Mapping(target = "sections", source = "configurationSections", qualifiedByName = "mapAndSortSections")
  WorkflowConfig toWorkflowConfig(ConfigurationVersion apiModel);

  /**
   * Maps and sorts configuration sections according to sortOrder.
   *
   * @param sections List of ConfigurationSection DTOs
   * @return Sorted list of WorkflowSectionConfig records
   */
  @Named("mapAndSortSections")
  default List<WorkflowSectionConfig> mapAndSortSections(List<ConfigurationSection> sections) {
    if (sections == null || sections.isEmpty()) {
      return Collections.emptyList();
    }
    List<WorkflowSectionConfig> result = new ArrayList<>();
    for (ConfigurationSection section : sections) {
      if (section != null) {
        result.add(toWorkflowSectionConfig(section));
      }
    }
    result.sort(Comparator.comparingInt(WorkflowSectionConfig::sortOrder));
    return result;
  }

  /**
   * Maps single ConfigurationSection to WorkflowSectionConfig record.
   *
   * @param section ConfigurationSection DTO
   * @return WorkflowSectionConfig record
   */
  default WorkflowSectionConfig toWorkflowSectionConfig(ConfigurationSection section) {
    if (section == null) {
      return null;
    }
    String sectionKey = "";
    String displayName = "";
    String ruleType = "";

    ConfigSectionDefinition def = section.getSectionDefinition();
    if (def != null) {
      sectionKey = def.getSectionKey() != null ? def.getSectionKey() : "";
      displayName = def.getDisplayName() != null ? def.getDisplayName() : sectionKey;
      ruleType = def.getRuleType() != null ? def.getRuleType().getValue() : "";
    }

    boolean required = section.getRequired() != null ? section.getRequired() : true;
    int sortOrder = section.getSortOrder() != null ? section.getSortOrder() : 0;
    List<WorkflowRuleConfig> rules = mapRules(section.getRules(), ruleType);

    return new WorkflowSectionConfig(sectionKey, displayName, ruleType, required, sortOrder, rules);
  }

  /**
   * Maps a list of Rule DTOs to WorkflowRuleConfig records.
   *
   * @param rules List of Rule DTOs
   * @param defaultRuleType Fallback rule type from section definition
   * @return List of WorkflowRuleConfig records
   */
  default List<WorkflowRuleConfig> mapRules(List<Rule> rules, String defaultRuleType) {
    if (rules == null || rules.isEmpty()) {
      return Collections.emptyList();
    }
    List<WorkflowRuleConfig> result = new ArrayList<>();
    for (Rule rule : rules) {
      if (rule != null) {
        result.add(toWorkflowRuleConfig(rule, defaultRuleType));
      }
    }
    return result;
  }

  /**
   * Maps single Rule DTO to WorkflowRuleConfig record.
   *
   * @param rule Rule DTO
   * @param defaultRuleType Fallback rule type
   * @return WorkflowRuleConfig record
   */
  default WorkflowRuleConfig toWorkflowRuleConfig(Rule rule, String defaultRuleType) {
    if (rule == null) {
      return null;
    }
    String ruleKey = rule.getRuleKey() != null ? rule.getRuleKey() : "";
    String ruleType =
        rule.getRuleType() != null
            ? rule.getRuleType().getValue()
            : (defaultRuleType != null ? defaultRuleType : "");
    String displayName = rule.getDisplayName() != null ? rule.getDisplayName() : ruleKey;
    String description = rule.getDescription() != null ? rule.getDescription() : "";
    Map<String, Object> metadata =
        rule.getMetadata() != null ? new HashMap<>(rule.getMetadata()) : Collections.emptyMap();

    return new WorkflowRuleConfig(ruleKey, ruleType, displayName, description, metadata);
  }
}
