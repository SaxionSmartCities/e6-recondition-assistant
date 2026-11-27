package nl.saxion.e6.reconditioner.workflow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import nl.saxion.e6.recondition.api.v1.model.ConfigSectionDefinition;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSection;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import nl.saxion.e6.recondition.api.v1.model.Rule;
import org.mapstruct.Mapper;
import org.mapstruct.Named;

/**
 * Mapper interface for translating OpenAPI ConfigurationVersion models into Temporal workflow
 * records.
 */
@Mapper(componentModel = "jakarta-cdi")
public interface WorkflowConfigMapper {

    /**
     * Maps OpenAPI ConfigurationVersion to WorkflowConfig record.
     *
     * @param apiModel The OpenAPI ConfigurationVersion DTO
     * @return Structured WorkflowConfig domain record
     */
    default WorkflowConfig toWorkflowConfig(ConfigurationVersion apiModel) {
        if (apiModel == null) {
            return null;
        }
        if (apiModel.getId() != null && apiModel.getId() <= 0) {
            throw new IllegalArgumentException("Configuration version ID must be positive when present");
        }
        if (apiModel.getVersionNumber() == null || apiModel.getVersionNumber() <= 0) {
            throw new IllegalArgumentException("Configuration version number must be positive");
        }
        requireKey(apiModel.getSchemaVersion(), "Schema version");
        List<Long> sourceIds = new ArrayList<>();
        if (apiModel.getSourceConfigurations() != null) {
            for (ConfigurationVersion source : apiModel.getSourceConfigurations()) {
                if (source == null || source.getId() == null || source.getId() <= 0) {
                    throw new IllegalArgumentException("Source configuration version ID must be positive");
                }
                sourceIds.add(source.getId());
            }
        }
        List<WorkflowSectionConfig> sections = mapAndSortSections(apiModel.getConfigurationSections());
        if (sections.isEmpty()) {
            throw new IllegalArgumentException("Configuration must contain at least one section");
        }
        Set<String> sectionKeys = new HashSet<>();
        Set<Integer> sectionOrders = new HashSet<>();
        for (WorkflowSectionConfig section : sections) {
            requireKey(section.sectionKey(), "Section key");
            if (!sectionKeys.add(section.sectionKey())) {
                throw new IllegalArgumentException("Duplicate section key: " + section.sectionKey());
            }
            if (!sectionOrders.add(section.sortOrder())) {
                throw new IllegalArgumentException("Duplicate section sort order: " + section.sortOrder());
            }
            if (!section.required()) {
                throw new IllegalArgumentException(
                        "Optional section is unsupported: " + section.sectionKey());
            }
            if (!Set.of("SAFETY_GATE", "INSPECTION_POINT").contains(section.ruleType())) {
                throw new IllegalArgumentException(
                        "Unsupported rule type in section " + section.sectionKey() + ": " + section.ruleType());
            }
            if (section.rules().isEmpty()) {
                throw new IllegalArgumentException("Section has no rules: " + section.sectionKey());
            }
            Set<String> ruleKeys = new HashSet<>();
            for (WorkflowRuleConfig rule : section.rules()) {
                requireKey(rule.ruleKey(), "Rule key");
                if (!ruleKeys.add(rule.ruleKey())) {
                    throw new IllegalArgumentException("Duplicate rule key: " + rule.ruleKey());
                }
                if (!section.ruleType().equals(rule.ruleType())) {
                    throw new IllegalArgumentException(
                            "Rule "
                                    + rule.ruleKey()
                                    + " has unsupported type "
                                    + rule.ruleType()
                                    + " in section "
                                    + section.sectionKey());
                }
                for (String key : rule.metadata().keySet()) {
                    if (key == null
                            || !Set.of("risk_action", "photo_required", "fixable", "corrective_action").contains(key)) {
                        throw new IllegalArgumentException(
                                "Unsupported metadata " + key + " on rule " + rule.ruleKey());
                    }
                }
                for (String key : List.of("photo_required", "fixable")) {
                    if (rule.metadata().containsKey(key) && !(rule.metadata().get(key) instanceof Boolean)) {
                        throw new IllegalArgumentException(key + " must be boolean on rule " + rule.ruleKey());
                    }
                }
                if ("SAFETY_GATE".equals(rule.ruleType())) {
                    Object action = rule.metadata().get("risk_action");
                    if (!(action instanceof String) || !"LOCK_JOB".equalsIgnoreCase((String) action)) {
                        throw new IllegalArgumentException(
                                "Safety rule " + rule.ruleKey() + " requires risk_action LOCK_JOB");
                    }
                } else if (rule.metadata().containsKey("risk_action")) {
                    throw new IllegalArgumentException(
                            "risk_action is unsupported on rule " + rule.ruleKey());
                }
                if (!"INSPECTION_POINT".equals(rule.ruleType()) && rule.metadata().containsKey("fixable")) {
                    throw new IllegalArgumentException("fixable is unsupported on rule " + rule.ruleKey());
                }
                if (rule.metadata().containsKey("corrective_action")) {
                    Object action = rule.metadata().get("corrective_action");
                    if (!"INSPECTION_POINT".equals(rule.ruleType())
                            || !Boolean.TRUE.equals(rule.metadata().get("fixable"))
                            || !(action instanceof String) || ((String) action).isBlank()) {
                        throw new IllegalArgumentException(
                                "corrective_action requires a fixable inspection rule and nonblank instruction: "
                                        + rule.ruleKey());
                    }
                }
            }
        }
        return new WorkflowConfig(
                apiModel.getId(),
                apiModel.getVersionNumber(),
                apiModel.getSchemaVersion(),
                sections,
                List.copyOf(sourceIds));
    }

    private static void requireKey(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }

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
            if (section == null) {
                throw new IllegalArgumentException("Configuration section must not be null");
            }
            if (sections.size() > 1 && section.getSortOrder() == null) {
                throw new IllegalArgumentException(
                        "Section sort order is required when multiple sections exist");
            }
            result.add(toWorkflowSectionConfig(section));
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
     * @param rules           List of Rule DTOs
     * @param defaultRuleType Fallback rule type from section definition
     * @return List of WorkflowRuleConfig records
     */
    default List<WorkflowRuleConfig> mapRules(List<Rule> rules, String defaultRuleType) {
        if (rules == null || rules.isEmpty()) {
            return Collections.emptyList();
        }
        List<WorkflowRuleConfig> result = new ArrayList<>();
        Set<Integer> orders = new HashSet<>();
        for (Rule rule : rules) {
            if (rule == null) {
                throw new IllegalArgumentException("Configuration rule must not be null");
            }
            if (rules.size() > 1 && (rule.getSortOrder() == null || !orders.add(rule.getSortOrder()))) {
                throw new IllegalArgumentException(
                        "Rules must have distinct sort orders: " + rule.getRuleKey());
            }
        }
        List<Rule> sortedRules = new ArrayList<>(rules);
        sortedRules.sort(
                Comparator.comparingInt(rule -> rule.getSortOrder() == null ? 0 : rule.getSortOrder()));
        for (Rule rule : sortedRules) {
            result.add(toWorkflowRuleConfig(rule, defaultRuleType));
        }
        return result;
    }

    /**
     * Maps single Rule DTO to WorkflowRuleConfig record.
     *
     * @param rule            Rule DTO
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
