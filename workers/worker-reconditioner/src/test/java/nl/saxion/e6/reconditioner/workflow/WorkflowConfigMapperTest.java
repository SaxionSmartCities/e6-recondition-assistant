package nl.saxion.e6.reconditioner.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;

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

    private ConfigurationVersion validVersion() {
        Rule rule = new Rule().ruleKey("check").sortOrder(1);
        ConfigurationSection section =
                new ConfigurationSection()
                        .sortOrder(1)
                        .required(true)
                        .sectionDefinition(
                                new ConfigSectionDefinition()
                                        .sectionKey("inspection")
                                        .ruleType(RuleType.INSPECTION_POINT))
                        .rules(List.of(rule));
        return new ConfigurationVersion()
                .versionNumber(1)
                .schemaVersion("1.0.0")
                .configurationSections(List.of(section));
    }

    @Test
    void rejectsUnsafeConfigurationsAndOrdersRules() {
        ConfigurationVersion version = validVersion();
        ConfigurationSection section = version.getConfigurationSections().get(0);
        Rule first = section.getRules().get(0);
        Rule second = new Rule().ruleKey("second").sortOrder(2);
        section.setRules(List.of(second, first));
        assertEquals(
                List.of("check", "second"),
                mapper.toWorkflowConfig(version).sections().get(0).rules().stream()
                        .map(WorkflowRuleConfig::ruleKey)
                        .toList());
        second.setSortOrder(1);
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        section.setRules(List.of(first));
        section.setRequired(false);
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        section.setRequired(true);
        section.setRules(List.of());
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        version.setConfigurationSections(List.of());
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
    }

    @Test
    void validatesExplicitCorrectiveActions() {
        ConfigurationVersion version = validVersion();
        Rule rule = version.getConfigurationSections().get(0).getRules().get(0);
        rule.setMetadata(Map.of("fixable", true, "corrective_action", "Clean the filter"));
        assertEquals("Clean the filter", mapper.toWorkflowConfig(version).sections().get(0)
                .rules().get(0).metadata().get("corrective_action"));
        for (Map<String, Object> metadata : List.<Map<String, Object>>of(
                Map.of("fixable", true, "corrective_action", " "),
                Map.of("fixable", true, "corrective_action", 123),
                Map.of("fixable", false, "corrective_action", "Clean"),
                Map.of("corrective_action", "Clean"))) {
            rule.setMetadata(metadata);
            assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        }
        version.getConfigurationSections().get(0).getSectionDefinition().setRuleType(RuleType.SAFETY_GATE);
        rule.setMetadata(Map.of("risk_action", "LOCK_JOB", "fixable", true, "corrective_action", "Clean"));
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
    }

    @Test
    void rejectsUnsupportedSafetyAndMetadata() {
        ConfigurationVersion version = validVersion();
        ConfigurationSection section = version.getConfigurationSections().get(0);
        Rule rule = section.getRules().get(0);
        section.getSectionDefinition().setRuleType(RuleType.SAFETY_GATE);
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        rule.setMetadata(Map.of("risk_action", "LOCK_JOB", "photo_required", "true"));
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        rule.setMetadata(Map.of("risk_action", "LOCK_JOB"));
        assertEquals(
                "SAFETY_GATE",
                mapper.toWorkflowConfig(version).sections().get(0).rules().get(0).ruleType());
        rule.setRuleType(RuleType.INSPECTION_POINT);
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        rule.setRuleType(null);
        section.getSectionDefinition().setRuleType(RuleType.APPROVED_ACTION);
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        section.getSectionDefinition().setRuleType(null);
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
    }

    @Test
    void rejectsAmbiguousOrderingAndUnknownMetadata() {
        ConfigurationVersion version = validVersion();
        ConfigurationSection first = version.getConfigurationSections().get(0);
        ConfigurationSection second = validVersion().getConfigurationSections().get(0);
        second.getSectionDefinition().setSectionKey("other");
        version.setConfigurationSections(List.of(first, second));
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        second.setSortOrder(null);
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        version.setConfigurationSections(List.of(first));
        first.setRules(List.of(new Rule().ruleKey("a"), new Rule().ruleKey("b").sortOrder(2)));
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        first.setRules(List.of(new Rule().ruleKey("a").metadata(Map.of("threshold", 5))));
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
    }

    @Test
    void testToWorkflowConfig_FullMappingAndSorting() {
        ConfigurationVersion version = new ConfigurationVersion();
        version.setId(42L);
        version.setVersionNumber(3);
        version.setSchemaVersion("2.1.0");

        ConfigurationSection sec1 = new ConfigurationSection();
        sec1.setSortOrder(20);
        sec1.setRequired(true);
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
        meta1.put("risk_action", "LOCK_JOB");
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
        assertTrue(secondSec.required());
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
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(emptyVersion));
        emptyVersion.setVersionNumber(2);
        emptyVersion.setSchemaVersion("1.0.0");
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(emptyVersion));
    }

    @Test
    void rejectsMissingSectionAndRuleKeys() {
        ConfigurationVersion version =
                new ConfigurationVersion().versionNumber(1).schemaVersion("1.0.0");
        ConfigurationSection section = new ConfigurationSection();
        version.setConfigurationSections(List.of(section));
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        section.setSectionDefinition(new ConfigSectionDefinition().sectionKey("inspection"));
        section.setRules(List.of(new Rule()));
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
    }

    @Test
    void preservesSourceIdsAndRejectsInvalidSources() {
        ConfigurationVersion version = validVersion();
        version.setVersionNumber(2);
        version.setSourceConfigurations(
                List.of(new ConfigurationVersion().id(41L), new ConfigurationVersion().id(42L)));
        WorkflowConfig result = mapper.toWorkflowConfig(version);
        assertNull(result.configurationVersionId());
        assertEquals(List.of(41L, 42L), result.sourceVersionIds());
        version.setSourceConfigurations(List.of(new ConfigurationVersion()));
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
    }

    @Test
    void oldActivityResultDeserializesWithoutSourceIds() throws Exception {
        WorkflowConfig result =
                new ObjectMapper()
                        .readValue(
                                "{\"configurationVersionId\":1,\"versionNumber\":1,\"schemaVersion\":\"1.0.0\",\"sections\":[]}",
                                WorkflowConfig.class);
        assertNull(result.sourceVersionIds());
        assertEquals(1L, result.configurationVersionId());
    }

    @Test
    void rejectsDuplicateKeysAndInvalidVersionValues() {
        ConfigurationVersion version =
                new ConfigurationVersion().versionNumber(0).schemaVersion("1.0.0");
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        version.setVersionNumber(1);
        version.setSchemaVersion(" ");
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        version.setSchemaVersion("1.0.0");
        ConfigurationSection section = validVersion().getConfigurationSections().get(0);
        version.setConfigurationSections(List.of(section, section));
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
        version.setConfigurationSections(List.of(section));
        section.setRules(
                List.of(
                        new Rule().ruleKey("check").sortOrder(1), new Rule().ruleKey("check").sortOrder(2)));
        assertThrows(IllegalArgumentException.class, () -> mapper.toWorkflowConfig(version));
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
