package nl.saxion.e6.reconditioner.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.api.v1.model.ConfigSectionDefinition;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSection;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import nl.saxion.e6.recondition.api.v1.model.Rule;
import nl.saxion.e6.recondition.api.v1.model.RuleType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class WorkflowConfigMapperTest {

  private WorkflowConfigMapper mapper;

  @BeforeEach
  void setUp() {
    mapper = Mappers.getMapper(WorkflowConfigMapper.class);
  }

  @Test
  void testToWorkflowConfig_FullMappingAndSorting() {
    ConfigurationVersion version = new ConfigurationVersion();
    version.setId(42L);
    version.setVersionNumber(3);
    version.setSchemaVersion("2.1.0");

    ConfigurationSection sec1 = new ConfigurationSection();
    sec1.setSortOrder(20);
    sec1.setRequired(false);
    ConfigSectionDefinition def1 = new ConfigSectionDefinition();
    def1.setSectionKey("safety-gate");
    def1.setDisplayName("Safety Gate Check");
    def1.setRuleType(RuleType.SAFETY_GATE);
    sec1.setSectionDefinition(def1);

    Rule rule1 = new Rule();
    rule1.setRuleKey("safe-power");
    rule1.setDisplayName("Power Disconnect");
    rule1.setDescription("Ensure device is disconnected from power.");
    rule1.setRuleType(RuleType.SAFETY_GATE);
    Map<String, Object> meta1 = new HashMap<>();
    meta1.put("photo_required", true);
    rule1.setMetadata(meta1);
    sec1.setRules(List.of(rule1));

    ConfigurationSection sec2 = new ConfigurationSection();
    sec2.setSortOrder(10);
    sec2.setRequired(true);
    ConfigSectionDefinition def2 = new ConfigSectionDefinition();
    def2.setSectionKey("initial-evidence");
    def2.setDisplayName("Initial Evidence");
    def2.setRuleType(RuleType.INSPECTION_POINT);
    sec2.setSectionDefinition(def2);

    Rule rule2 = new Rule();
    rule2.setRuleKey("inspect-visual");
    rule2.setDisplayName("Visual Inspection");
    sec2.setRules(List.of(rule2));

    List<ConfigurationSection> sections = new ArrayList<>();
    sections.add(sec1);
    sections.add(sec2);
    version.setConfigurationSections(sections);

    WorkflowConfig result = mapper.toWorkflowConfig(version);

    assertNotNull(result);
    assertEquals(42L, result.configurationVersionId());
    assertEquals(3, result.versionNumber());
    assertEquals("2.1.0", result.schemaVersion());
    assertNotNull(result.sections());
    assertEquals(2, result.sections().size());

    // Verify sort order: sec2 (sortOrder 10) should come before sec1 (sortOrder 20)
    WorkflowSectionConfig firstSec = result.sections().get(0);
    assertEquals("initial-evidence", firstSec.sectionKey());
    assertEquals("Initial Evidence", firstSec.displayName());
    assertEquals("INSPECTION_POINT", firstSec.ruleType());
    assertTrue(firstSec.required());
    assertEquals(10, firstSec.sortOrder());
    assertEquals(1, firstSec.rules().size());

    WorkflowRuleConfig r2 = firstSec.rules().get(0);
    assertEquals("inspect-visual", r2.ruleKey());
    assertEquals("INSPECTION_POINT", r2.ruleType());
    assertEquals("Visual Inspection", r2.displayName());
    assertEquals("", r2.description());
    assertNotNull(r2.metadata());
    assertTrue(r2.metadata().isEmpty());

    WorkflowSectionConfig secondSec = result.sections().get(1);
    assertEquals("safety-gate", secondSec.sectionKey());
    assertEquals("Safety Gate Check", secondSec.displayName());
    assertEquals("SAFETY_GATE", secondSec.ruleType());
    assertFalse(secondSec.required());
    assertEquals(20, secondSec.sortOrder());
    assertEquals(1, secondSec.rules().size());

    WorkflowRuleConfig r1 = secondSec.rules().get(0);
    assertEquals("safe-power", r1.ruleKey());
    assertEquals("SAFETY_GATE", r1.ruleType());
    assertEquals("Power Disconnect", r1.displayName());
    assertEquals("Ensure device is disconnected from power.", r1.description());
    assertEquals(true, r1.metadata().get("photo_required"));
  }

  @Test
  void testToWorkflowConfig_NullHandlingAndDefaults() {
    assertNull(mapper.toWorkflowConfig(null));

    ConfigurationVersion emptyVersion = new ConfigurationVersion();
    WorkflowConfig result = mapper.toWorkflowConfig(emptyVersion);

    assertNotNull(result);
    assertEquals(1L, result.configurationVersionId());
    assertEquals(1, result.versionNumber());
    assertEquals("1.0.0", result.schemaVersion());
    assertNotNull(result.sections());
    assertTrue(result.sections().isEmpty());
  }

  @Test
  void testToWorkflowSectionConfig_NullDefinitionAndRules() {
    assertNull(mapper.toWorkflowSectionConfig(null));

    ConfigurationSection section = new ConfigurationSection();
    WorkflowSectionConfig result = mapper.toWorkflowSectionConfig(section);

    assertNotNull(result);
    assertEquals("", result.sectionKey());
    assertEquals("", result.displayName());
    assertEquals("", result.ruleType());
    assertTrue(result.required());
    assertEquals(0, result.sortOrder());
    assertNotNull(result.rules());
    assertTrue(result.rules().isEmpty());
  }

  @Test
  void testToWorkflowRuleConfig_NullAndFallback() {
    assertNull(mapper.toWorkflowRuleConfig(null, "INSPECTION_POINT"));

    Rule rule = new Rule();
    WorkflowRuleConfig result = mapper.toWorkflowRuleConfig(rule, "FALLBACK_TYPE");

    assertNotNull(result);
    assertEquals("", result.ruleKey());
    assertEquals("FALLBACK_TYPE", result.ruleType());
    assertEquals("", result.displayName());
    assertEquals("", result.description());
    assertNotNull(result.metadata());
    assertTrue(result.metadata().isEmpty());
  }
}
