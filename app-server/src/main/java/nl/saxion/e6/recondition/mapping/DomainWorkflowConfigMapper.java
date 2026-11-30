package nl.saxion.e6.recondition.mapping;

import java.util.Comparator;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.Rule;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSectionConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Maps an already merged domain configuration to its executable representation. */
@Mapper
public interface DomainWorkflowConfigMapper {
  default WorkflowConfig toWorkflowConfig(ConfigurationVersion source) {
    return toWorkflowConfig(source, List.of());
  }

  default WorkflowConfig toWorkflowConfig(ConfigurationVersion source, List<ConfigurationVersion> sources) {
    if (source == null) return null;
    return mapVersion(source, sources.stream().map(ConfigurationVersion::getId).toList());
  }

  @Mapping(target = "configurationVersionId", source = "source.id")
  @Mapping(target = "versionNumber", source = "source.versionNumber")
  @Mapping(target = "schemaVersion", source = "source.schemaVersion")
  @Mapping(target = "sections", source = "source.configurationSections")
  @Mapping(target = "sourceVersionIds", source = "sourceVersionIds")
  WorkflowConfig mapVersion(ConfigurationVersion source, List<Long> sourceVersionIds);

  default List<WorkflowSectionConfig> mapSections(List<ConfigurationSection> sections) {
    return sections.stream().sorted(Comparator.comparingInt(s -> s.getSortOrder() == null ? 0 : s.getSortOrder()))
        .map(this::mapSection).toList();
  }

  @Mapping(target = "sectionKey", source = "sectionDefinition.sectionKey")
  @Mapping(target = "displayName", expression = "java(sectionName(source))")
  @Mapping(target = "ruleType", source = "sectionDefinition.ruleType")
  @Mapping(target = "rules", expression = "java(mapRules(source))")
  WorkflowSectionConfig mapSection(ConfigurationSection source);

  default String sectionName(ConfigurationSection section) {
    var definition = section.getSectionDefinition();
    return definition.getDisplayName() == null ? definition.getSectionKey() : definition.getDisplayName();
  }

  default List<WorkflowRuleConfig> mapRules(ConfigurationSection section) {
    String type = section.getSectionDefinition().getRuleType().name();
    return section.getRules().stream()
        .sorted(Comparator.comparingInt(link -> link.getSortOrder() == null ? 0 : link.getSortOrder()))
        .map(link -> mapRule(link, type)).toList();
  }

  default WorkflowRuleConfig mapRule(ConfigSectionRule link, String type) {
    Rule rule = link.getRule();
    return new WorkflowRuleConfig(rule.getRuleKey(), rule.getRuleType() == null ? type : rule.getRuleType().name(),
        rule.getDisplayName() == null ? rule.getRuleKey() : rule.getDisplayName(),
        rule.getDescription() == null ? "" : rule.getDescription(), rule.getRiskAction(),
        rule.getFixable(), rule.getCorrectiveAction(), rule.getPhotoRequired());
  }
}