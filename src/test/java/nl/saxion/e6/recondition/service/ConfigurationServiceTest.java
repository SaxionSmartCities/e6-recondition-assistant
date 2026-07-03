package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.ConfigurationSection;
import nl.saxion.e6.recondition.domain.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.domain.RuleDefinition;
import nl.saxion.e6.recondition.mapping.ConfigurationVersionMapper;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConfigurationServiceTest {

  @Spy private ObjectMapper objectMapper = new ObjectMapper();

  @Mock private ConfigurationVersionDao configurationVersionDao;
  @Mock private ConfigurationPayloadDao configurationPayloadDao;
  @Mock private ConfigurationVersionMapper configurationVersionMapper;

  @InjectMocks private ConfigurationService configurationService;

  private ConfigurationVersion baseVersion;
  private ConfigurationVersion overrideVersion;

  @BeforeEach
  void setUp() {
    baseVersion = new ConfigurationVersion();
    overrideVersion = new ConfigurationVersion();
  }

  @Test
  void testMergeConfiguration_Inherit() throws Exception {
    // Arrange
    ConfigSectionDefinition def = new ConfigSectionDefinition();
    def.setSectionKey("test-section");

    ConfigurationSection baseSection = new ConfigurationSection();
    baseSection.setSectionDefinition(def);
    baseSection.setOverrideMode(OverrideModeType.INHERIT);
    baseSection.setSortOrder(1);
    baseVersion.setConfigurationSections(List.of(baseSection));

    ConfigurationSection overrideSection = new ConfigurationSection();
    overrideSection.setSectionDefinition(def);
    overrideSection.setOverrideMode(OverrideModeType.INHERIT);
    overrideVersion.setConfigurationSections(List.of(overrideSection));

    // Act
    Method mergeMethod =
        ConfigurationService.class.getDeclaredMethod(
            "mergeConfiguration", ConfigurationVersion.class, ConfigurationVersion.class);
    mergeMethod.setAccessible(true);
    ConfigurationVersion result =
        (ConfigurationVersion)
            mergeMethod.invoke(configurationService, baseVersion, overrideVersion);

    // Assert
    assertNotNull(result);
    assertEquals(1, result.getConfigurationSections().size());
    ConfigurationSection resultSection = result.getConfigurationSections().get(0);
    assertEquals("test-section", resultSection.getSectionDefinition().getSectionKey());
    assertEquals(1, resultSection.getSortOrder());
  }

  @Test
  void testMergeConfiguration_Replace() throws Exception {
    // Arrange
    ConfigSectionDefinition def = new ConfigSectionDefinition();
    def.setSectionKey("test-section");

    ConfigurationSection baseSection = new ConfigurationSection();
    baseSection.setSectionDefinition(def);
    baseSection.setSortOrder(1);
    baseVersion.setConfigurationSections(List.of(baseSection));

    ConfigurationSection overrideSection = new ConfigurationSection();
    overrideSection.setSectionDefinition(def);
    overrideSection.setOverrideMode(OverrideModeType.REPLACE);
    overrideSection.setSortOrder(2);
    overrideVersion.setConfigurationSections(List.of(overrideSection));

    // Act
    Method mergeMethod =
        ConfigurationService.class.getDeclaredMethod(
            "mergeConfiguration", ConfigurationVersion.class, ConfigurationVersion.class);
    mergeMethod.setAccessible(true);
    ConfigurationVersion result =
        (ConfigurationVersion)
            mergeMethod.invoke(configurationService, baseVersion, overrideVersion);

    // Assert
    assertNotNull(result);
    assertEquals(1, result.getConfigurationSections().size());
    ConfigurationSection resultSection = result.getConfigurationSections().get(0);
    assertEquals(2, resultSection.getSortOrder());
  }

  @Test
  void testMergeConfiguration_MergeMetadata() throws Exception {
    // Arrange
    ConfigSectionDefinition def = new ConfigSectionDefinition();
    def.setSectionKey("test-section");

    RuleDefinition ruleDef = new RuleDefinition();
    ruleDef.setRuleKey("rule-1");
    ruleDef.setMetadata("{\"a\": 1, \"b\": 2}");

    ConfigSectionRule baseRule = new ConfigSectionRule();
    baseRule.setRuleDefinition(ruleDef);

    ConfigurationSection baseSection = new ConfigurationSection();
    baseSection.setSectionDefinition(def);
    baseSection.setRules(List.of(baseRule));
    baseVersion.setConfigurationSections(List.of(baseSection));

    RuleDefinition overrideRuleDef = new RuleDefinition();
    overrideRuleDef.setRuleKey("rule-1");
    overrideRuleDef.setMetadata("{\"b\": 3, \"c\": 4}");

    ConfigSectionRule overrideRule = new ConfigSectionRule();
    overrideRule.setRuleDefinition(overrideRuleDef);

    ConfigurationSection overrideSection = new ConfigurationSection();
    overrideSection.setSectionDefinition(def);
    overrideSection.setOverrideMode(OverrideModeType.MERGE);
    overrideSection.setRules(List.of(overrideRule));
    overrideVersion.setConfigurationSections(List.of(overrideSection));

    // Act
    Method mergeMethod =
        ConfigurationService.class.getDeclaredMethod(
            "mergeConfiguration", ConfigurationVersion.class, ConfigurationVersion.class);
    mergeMethod.setAccessible(true);
    ConfigurationVersion result =
        (ConfigurationVersion)
            mergeMethod.invoke(configurationService, baseVersion, overrideVersion);

    // Assert
    assertNotNull(result);
    ConfigurationSection resultSection = result.getConfigurationSections().get(0);
    ConfigSectionRule resultRule = resultSection.getRules().get(0);
    String metadata = resultRule.getRuleDefinition().getMetadata();
    assertTrue(metadata.contains("\"a\":1"));
    assertTrue(metadata.contains("\"b\":3"));
    assertTrue(metadata.contains("\"c\":4"));
  }

  @Test
  void testMergeConfiguration_Append() throws Exception {
    // Arrange
    ConfigSectionDefinition def = new ConfigSectionDefinition();
    def.setSectionKey("test-section");

    RuleDefinition rule1 = new RuleDefinition();
    rule1.setRuleKey("rule-1");
    ConfigSectionRule baseRule1 = new ConfigSectionRule();
    baseRule1.setRuleDefinition(rule1);
    baseRule1.setSortOrder(1);

    ConfigurationSection baseSection = new ConfigurationSection();
    baseSection.setSectionDefinition(def);
    baseSection.setRules(List.of(baseRule1));
    baseVersion.setConfigurationSections(List.of(baseSection));

    RuleDefinition rule2 = new RuleDefinition();
    rule2.setRuleKey("rule-2");
    ConfigSectionRule overrideRule2 = new ConfigSectionRule();
    overrideRule2.setRuleDefinition(rule2);
    overrideRule2.setSortOrder(2);

    ConfigurationSection overrideSection = new ConfigurationSection();
    overrideSection.setSectionDefinition(def);
    overrideSection.setOverrideMode(OverrideModeType.APPEND);
    overrideSection.setRules(List.of(overrideRule2));
    overrideVersion.setConfigurationSections(List.of(overrideSection));

    // Act
    Method mergeMethod =
        ConfigurationService.class.getDeclaredMethod(
            "mergeConfiguration", ConfigurationVersion.class, ConfigurationVersion.class);
    mergeMethod.setAccessible(true);
    ConfigurationVersion result =
        (ConfigurationVersion)
            mergeMethod.invoke(configurationService, baseVersion, overrideVersion);

    // Assert
    assertNotNull(result);
    ConfigurationSection resultSection = result.getConfigurationSections().get(0);
    assertEquals(2, resultSection.getRules().size());
    assertEquals("rule-1", resultSection.getRules().get(0).getRuleDefinition().getRuleKey());
    assertEquals("rule-2", resultSection.getRules().get(1).getRuleDefinition().getRuleKey());
  }

  @Test
  void testMergeConfiguration_Locked() throws Exception {
    // Arrange
    ConfigSectionDefinition def = new ConfigSectionDefinition();
    def.setSectionKey("test-section");

    ConfigurationSection baseSection = new ConfigurationSection();
    baseSection.setSectionDefinition(def);
    baseSection.setOverrideMode(OverrideModeType.LOCKED);
    baseSection.setSortOrder(1);
    baseVersion.setConfigurationSections(List.of(baseSection));

    ConfigurationSection overrideSection = new ConfigurationSection();
    overrideSection.setSectionDefinition(def);
    overrideSection.setOverrideMode(OverrideModeType.REPLACE);
    overrideSection.setSortOrder(2);
    overrideVersion.setConfigurationSections(List.of(overrideSection));

    // Act
    Method mergeMethod =
        ConfigurationService.class.getDeclaredMethod(
            "mergeConfiguration", ConfigurationVersion.class, ConfigurationVersion.class);
    mergeMethod.setAccessible(true);
    ConfigurationVersion result =
        (ConfigurationVersion)
            mergeMethod.invoke(configurationService, baseVersion, overrideVersion);

    // Assert
    assertNotNull(result);
    ConfigurationSection resultSection = result.getConfigurationSections().get(0);
    assertEquals(1, resultSection.getSortOrder()); // Locked, so keeps base
  }

  @Test
  void testGetEffectiveConfigurationPayload_Cached() throws Exception {
    // Arrange
    DeviceType deviceType = new DeviceType();
    deviceType.setId(1L);
    deviceType.setDisplayName("TV");
    Organization organization = new Organization();
    organization.setId(1L);
    organization.setCode("ORG1");

    ConfigurationVersion cv = new ConfigurationVersion();
    cv.setId(100L);

    ConfigurationPayload cachedPayload = new ConfigurationPayload();
    cachedPayload.setPayload("{}");

    when(configurationVersionDao.findEffective(
            deviceType, organization, ConfigSetScopeType.ORGANIZATION))
        .thenReturn(Optional.of(cv));
    when(configurationPayloadDao.find(100L)).thenReturn(Optional.of(cachedPayload));

    // Act
    ConfigurationPayload result =
        configurationService.getEffectiveConfigurationPayload(deviceType, organization);

    // Assert
    assertNotNull(result);
    assertEquals("{}", result.getPayload());
    verify(configurationPayloadDao, times(1)).find(100L);
    verify(configurationPayloadDao, never()).save(any());
  }

  @Test
  void testGetEffectiveConfigurationPayload_NotCached() throws Exception {
    // Arrange
    DeviceType deviceType = new DeviceType();
    deviceType.setId(1L);
    deviceType.setDisplayName("TV");
    Organization organization = new Organization();
    organization.setId(1L);
    organization.setCode("ORG1");

    ConfigurationVersion cv = new ConfigurationVersion();
    cv.setId(100L);
    cv.setConfigurationSections(List.of());

    when(configurationVersionDao.findEffective(
            deviceType, organization, ConfigSetScopeType.ORGANIZATION))
        .thenReturn(Optional.of(cv));
    when(configurationVersionDao.findEffective(deviceType, null, ConfigSetScopeType.GLOBAL))
        .thenReturn(Optional.empty());
    when(configurationPayloadDao.find(100L)).thenReturn(Optional.empty());
    when(configurationVersionMapper.mapEffectiveConfiguration(any()))
        .thenReturn(new nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion());

    // Act
    ConfigurationPayload result =
        configurationService.getEffectiveConfigurationPayload(deviceType, organization);

    // Assert
    assertNotNull(result);
    assertNotNull(result.getPayload());
    verify(configurationPayloadDao, times(1)).find(100L);
    verify(configurationPayloadDao, times(1)).save(any());
  }
}
