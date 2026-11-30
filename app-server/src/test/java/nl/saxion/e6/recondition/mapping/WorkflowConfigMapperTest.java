package nl.saxion.e6.recondition.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.api.v1.model.ConfigSectionDefinition;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSection;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import nl.saxion.e6.recondition.api.v1.model.Rule;
import nl.saxion.e6.recondition.api.v1.model.RuleType;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRuleConfig;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class WorkflowConfigMapperTest {
  private final WorkflowConfigMapper mapper = Mappers.getMapper(WorkflowConfigMapper.class);

  @Test
  void rejectsMalformedSnapshotJson() {
    ObjectMapper json = new ObjectMapper();
    assertThrows(com.fasterxml.jackson.core.JsonProcessingException.class,
        () -> json.readValue("{ invalid", ConfigurationVersion.class));
  }

  private Rule rule(String key, int order) {
    return new Rule().ruleKey(key).sortOrder(order);
  }

  private ConfigurationSection section(String key, int order, RuleType type, Rule... rules) {
    return new ConfigurationSection().sortOrder(order).required(true)
        .sectionDefinition(new ConfigSectionDefinition().sectionKey(key).ruleType(type))
        .rules(List.of(rules));
  }

  private ConfigurationVersion version(ConfigurationSection... sections) {
    return new ConfigurationVersion().id(10L).versionNumber(2).schemaVersion("1")
        .sourceConfigurations(List.of(new ConfigurationVersion().id(3L)))
        .configurationSections(List.of(sections));
  }

  @Test
  void mapsDomainConfigurationThroughJsonToWorkflowConfig() throws Exception {
    ConfigurationVersionMapper versionMapper = Mappers.getMapper(ConfigurationVersionMapper.class);
    ConfigurationSectionMapper sectionMapper = Mappers.getMapper(ConfigurationSectionMapper.class);
    inject(versionMapper, "configurationSetMapper", Mappers.getMapper(ConfigurationSetMapper.class));
    inject(versionMapper, "configurationSectionMapper", sectionMapper);
    inject(sectionMapper, "organizationMapper", Mappers.getMapper(OrganizationMapper.class));
    sectionMapper.ruleMapper = Mappers.getMapper(RuleMapper.class);

    nl.saxion.e6.recondition.domain.entity.ConfigurationVersion domain =
        new nl.saxion.e6.recondition.domain.entity.ConfigurationVersion();
    domain.setId(10L);
    domain.setVersionNumber(2);
    domain.setSchemaVersion("1");
    nl.saxion.e6.recondition.domain.entity.ConfigurationVersion source =
        new nl.saxion.e6.recondition.domain.entity.ConfigurationVersion();
    source.setId(3L);
    domain.setSourceConfigurations(List.of(source));

    var safety = domainRule("safety", nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE);
    safety.setRiskAction("LOCK_JOB");
    safety.setPhotoRequired(nl.saxion.e6.recondition.domain.PhotoRequiredType.YES);
    var repair = domainRule("repair", nl.saxion.e6.recondition.domain.RuleType.INSPECTION_POINT);
    repair.setFixable(true);
    repair.setCorrectiveAction("Repair");
    repair.setPhotoRequired(nl.saxion.e6.recondition.domain.PhotoRequiredType.ON_UNACCEPTABLE_OUTCOME);
    var first = domainRule("first", nl.saxion.e6.recondition.domain.RuleType.INSPECTION_POINT);
    first.setFixable(false);
    first.setPhotoRequired(nl.saxion.e6.recondition.domain.PhotoRequiredType.NO);
    domain.setConfigurationSections(List.of(
        domainSection("inspection", 2, nl.saxion.e6.recondition.domain.RuleType.INSPECTION_POINT,
            link(repair, 2), link(first, 1)),
        domainSection("safety", 1, nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE,
            link(safety, 1))));

    ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    String serialized = json.writeValueAsString(versionMapper.mapEffectiveConfiguration(domain));
    ConfigurationVersion api = json.readValue(serialized, ConfigurationVersion.class);
    WorkflowConfig result = mapper.toWorkflowConfig(api);

    assertEquals(10L, result.configurationVersionId());
    assertEquals(2, result.versionNumber());
    assertEquals("1", result.schemaVersion());
    assertEquals(List.of(3L), result.sourceVersionIds());
    assertEquals(List.of("safety", "inspection"), result.sections().stream().map(s -> s.sectionKey()).toList());
    assertEquals(List.of(1, 2), result.sections().stream().map(s -> s.sortOrder()).toList());
    assertEquals(List.of(true, true), result.sections().stream().map(s -> s.required()).toList());
    assertEquals(Map.of("risk_action", "LOCK_JOB", "photo_required", "YES"),
        result.sections().get(0).rules().get(0).metadata());
    assertEquals(List.of("first", "repair"), result.sections().get(1).rules().stream().map(WorkflowRuleConfig::ruleKey).toList());
    assertEquals(Map.of("fixable", false, "photo_required", "NO"), result.sections().get(1).rules().get(0).metadata());
    assertEquals(Map.of("fixable", true, "corrective_action", "Repair", "photo_required", "ON_UNACCEPTABLE_OUTCOME"),
        result.sections().get(1).rules().get(1).metadata());

    domain.getConfigurationSections().get(0).setRequired(false);
    ConfigurationVersion optionalApi = json.readValue(
        json.writeValueAsString(versionMapper.mapEffectiveConfiguration(domain)), ConfigurationVersion.class);
    assertEquals(false, optionalApi.getConfigurationSections().get(0).getRequired());
    WorkflowConfig optionalResult = mapper.toWorkflowConfig(optionalApi);
    assertEquals(List.of(true, true), optionalResult.sections().stream().map(s -> s.required()).toList());
  }

  private static void inject(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }

  private static nl.saxion.e6.recondition.domain.entity.Rule domainRule(
      String key, nl.saxion.e6.recondition.domain.RuleType type) {
    var rule = new nl.saxion.e6.recondition.domain.entity.Rule();
    rule.setRuleKey(key);
    rule.setDisplayName(key);
    rule.setRuleType(type);
    return rule;
  }

  private static nl.saxion.e6.recondition.domain.entity.ConfigSectionRule link(
      nl.saxion.e6.recondition.domain.entity.Rule rule, int order) {
    var link = new nl.saxion.e6.recondition.domain.entity.ConfigSectionRule();
    link.setRule(rule);
    link.setSortOrder(order);
    return link;
  }

  private static nl.saxion.e6.recondition.domain.entity.ConfigurationSection domainSection(
      String key, int order, nl.saxion.e6.recondition.domain.RuleType type,
      nl.saxion.e6.recondition.domain.entity.ConfigSectionRule... rules) {
    var definition = new nl.saxion.e6.recondition.domain.entity.ConfigSectionDefinition();
    definition.setSectionKey(key);
    definition.setDisplayName(key);
    definition.setRuleType(type);
    var section = new nl.saxion.e6.recondition.domain.entity.ConfigurationSection();
    section.setSectionDefinition(definition);
    section.setSortOrder(order);
    section.setRequired(true);
    section.setRules(List.of(rules));
    return section;
  }

  @Test
  void ordersSectionsAndRulesAndPreservesMetadata() {
    Rule safety = rule("safety", 1).riskAction("LOCK_JOB");
    Rule inspection = rule("repair", 2).fixable(true).correctiveAction("Repair");
    ConfigurationVersion version = version(
        section("inspection", 2, RuleType.INSPECTION_POINT, inspection, rule("first", 1)),
        section("safety", 1, RuleType.SAFETY_GATE, safety));
    WorkflowConfig result = mapper.toWorkflowConfig(version);
    assertEquals(10L, result.configurationVersionId());
    assertEquals(2, result.versionNumber());
    assertEquals("1", result.schemaVersion());
    assertEquals(List.of(3L), result.sourceVersionIds());
    assertEquals(List.of("safety", "inspection"), result.sections().stream().map(s -> s.sectionKey()).toList());
    assertEquals(Map.of("risk_action", "LOCK_JOB"), result.sections().get(0).rules().get(0).metadata());
    assertEquals(List.of("first", "repair"), result.sections().get(1).rules().stream().map(WorkflowRuleConfig::ruleKey).toList());
    assertEquals(Map.of("fixable", true, "corrective_action", "Repair"), result.sections().get(1).rules().get(1).metadata());
    assertEquals("repair", version.getConfigurationSections().get(0).getRules().get(0).getRuleKey());
    assertNull(mapper.toWorkflowConfig(null));
  }

  @Test
  void preservesApprovedActionInstructionsInOrder() {
    Rule later = rule("later", 2).ruleType(RuleType.APPROVED_ACTION).description("Disconnect power");
    Rule first = rule("first", 1).description("Obtain approval");
    var section = mapper.toWorkflowConfig(version(
        section("actions", 1, RuleType.APPROVED_ACTION, later, first))).sections().get(0);

    assertEquals("APPROVED_ACTION", section.ruleType());
    assertEquals(true, section.required());
    assertEquals(List.of("first", "later"), section.rules().stream().map(WorkflowRuleConfig::ruleKey).toList());
    assertEquals(List.of("Obtain approval", "Disconnect power"),
        section.rules().stream().map(WorkflowRuleConfig::description).toList());
    assertEquals(List.of("APPROVED_ACTION", "APPROVED_ACTION"),
        section.rules().stream().map(WorkflowRuleConfig::ruleType).toList());
    later.setRuleType(RuleType.INSPECTION_POINT);
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(
        section("actions", 1, RuleType.APPROVED_ACTION, later, first))));
  }

  @Test
  void preservesAllPhotoPolicies() {
    for (Rule.PhotoRequiredEnum policy : Rule.PhotoRequiredEnum.values()) {
      Rule rule = rule("photo", 1).photoRequired(policy);
      assertEquals(policy.name(), mapper.toWorkflowConfig(version(section("inspection", 1,
          RuleType.INSPECTION_POINT, rule))).sections().get(0).rules().get(0).metadata().get("photo_required"));
    }
  }

  @Test
  void rejectsAmbiguousOrderingAndInvalidIdentifiers() {
    ConfigurationSection a = section("a", 1, RuleType.INSPECTION_POINT, rule("one", 1));
    ConfigurationSection b = section("b", 1, RuleType.INSPECTION_POINT, rule("two", 1));
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(a, b)));
    b.setSortOrder(null);
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(a, b)));
    a.setRules(List.of(rule("one", 1), rule("two", 1)));
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(a)));
    a.getRules().get(1).setSortOrder(null);
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(a)));
    a.setRules(List.of(rule("one", 1), rule("one", 2)));
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(a)));
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version()));
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(a).versionNumber(0)));
  }

  @Test
  void rejectsUnsupportedSafetyMetadataAndTypes() {
    Rule safety = rule("safety", 1);
    ConfigurationSection section = section("safety", 1, RuleType.SAFETY_GATE, safety);
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(section)));
    safety.setRiskAction("IGNORE");
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(section)));
    safety.setRiskAction("LOCK_JOB");
    safety.setFixable(false);
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(section)));
    safety.setFixable(null);
    safety.setRuleType(RuleType.INSPECTION_POINT);
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(section)));
    Rule inspection = rule("inspection", 1).correctiveAction("Repair");
    ConfigurationSection inspectionSection = section("inspection", 1, RuleType.INSPECTION_POINT, inspection);
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(inspectionSection)));
    inspection.setFixable(true);
    inspection.setCorrectiveAction(" ");
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(inspectionSection)));
    inspection.setCorrectiveAction(null);
    inspection.setRiskAction("LOCK_JOB");
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(inspectionSection)));
    inspectionSection.setRequired(false);
    assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version(inspectionSection)));
  }
}