package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.domain.entity.*;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.SourceConfiguration;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.SourceConfigurationSet;
import org.junit.jupiter.api.Test;

class WorkflowSnapshotSourceConfigurationsTest {
  @Test
  void mapsFamilyAndTypeSourcesInOrderAndPinsSerializedDescriptions() throws Exception {
    var resolver = new WorkflowSnapshotResolver();
    var family = version(1, "Family");
    var type = version(2, "Type");
    family.setConfigurationSections(List.of(section()));
    type.setConfigurationSections(List.of());

    var snapshot = resolver.resolveVersions(family, type);
    assertEquals(List.of(
        new SourceConfiguration(1L, 1, ConfigVersionStateType.PUBLISHED,
            new SourceConfigurationSet(1L, "Family", ConfigSetScopeType.ORGANIZATION)),
        new SourceConfiguration(2L, 2, ConfigVersionStateType.PUBLISHED,
            new SourceConfigurationSet(2L, "Type", ConfigSetScopeType.ORGANIZATION))),
        snapshot.sourceConfigurations());
    family.getConfigurationSet().setDisplayName("Changed");
    type.setStatus(ConfigVersionStateType.DRAFT);
    var mapper = new ObjectMapper();
    var json = mapper.valueToTree(snapshot);
    assertEquals("Family", json.path("sourceConfigurations").get(0).path("configurationSet").path("displayName").asText());
    assertEquals("PUBLISHED", json.path("sourceConfigurations").get(1).path("status").asText());
    assertEquals("ORGANIZATION", json.path("sourceConfigurations").get(1).path("configurationSet").path("scopeType").asText());
    assertTrue(json.path("global").isMissingNode());
    assertTrue(json.path("organization").isMissingNode());
    assertEquals(snapshot, mapper.treeToValue(json, WorkflowSnapshot.class));
  }

  @Test
  void standaloneTypeOmitsFamilySource() throws Exception {
    var resolver = new WorkflowSnapshotResolver();
    var family = version(1, "Family");
    family.setConfigurationSections(List.of(section()));
    var type = version(2, "Type");
    type.setTypeUsesFamily(false);
    type.setConfigurationSections(List.of(section()));

    var snapshot = resolver.resolveSelection(new WorkflowSnapshotResolver.Selection(List.of(family), List.of(type)));
    assertEquals(List.of(2L), snapshot.sourceConfigurations().stream().map(SourceConfiguration::id).toList());
  }

  @Test
  void familyOnlyContainsOneMappedSource() {
    var resolver = new WorkflowSnapshotResolver();
    var family = version(1, "Family");
    family.setConfigurationSections(List.of(section()));

    var snapshot = resolver.resolveVersions(family, null);
    assertEquals(List.of(new SourceConfiguration(1L, 1, ConfigVersionStateType.PUBLISHED,
        new SourceConfigurationSet(1L, "Family", ConfigSetScopeType.ORGANIZATION))), snapshot.sourceConfigurations());
  }

  private static ConfigurationVersion version(long id, String name) {
    var organization = new Organization();
    organization.setDisplayName("Workshop");
    var set = new ConfigurationSet();
    set.setId(id);
    set.setDisplayName(name);
    set.setScopeType(ConfigSetScopeType.ORGANIZATION);
    set.setOrganization(organization);
    var version = new ConfigurationVersion();
    version.setId(id);
    version.setVersionNumber((int) id);
    version.setStatus(ConfigVersionStateType.PUBLISHED);
    version.setConfigurationSet(set);
    return version;
  }

  private static ConfigurationSection section() {
    var definition = new ConfigSectionDefinition();
    definition.setSectionKey("check");
    definition.setDisplayName("Check");
    definition.setPhaseType(WorkflowPhaseType.SAFETY_CHECK);
    var rule = new Rule();
    rule.setId(1L);
    rule.setRuleKey("safety");
    rule.setDisplayName("Safety");
    rule.setRuleType(RuleType.SAFETY_GATE);
    rule.setHazardousAnswer(WorkflowSnapshot.HazardousAnswer.YES);
    var link = new ConfigSectionRule();
    link.setId(new ConfigSectionRuleId(1L, 1L));
    link.setRule(rule);
    link.setSortOrder(0);
    var section = new ConfigurationSection();
    section.setId(1L);
    section.setSortOrder(0);
    section.setSectionDefinition(definition);
    section.setOverrideMode(OverrideModeType.REPLACE);
    section.setRules(List.of(link));
    return section;
  }
}