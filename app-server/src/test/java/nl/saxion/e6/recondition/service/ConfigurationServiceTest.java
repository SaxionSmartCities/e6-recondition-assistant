package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import nl.saxion.e6.recondition.domain.entity.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.domain.entity.Rule;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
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

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private ConfigurationVersionDao configurationVersionDao;
    @Mock
    private ConfigurationPayloadDao configurationPayloadDao;
    @Mock
    private ConfigurationVersionMapper configurationVersionMapper;

    @InjectMocks
    private ConfigurationService configurationService;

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
        overrideVersion.setSchemaVersion("1.2.3");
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
        assertEquals("1.2.3", result.getSchemaVersion());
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
    void testMergeConfiguration_MergeKeepsExistingRulesAndAddsNewOnes() throws Exception {
        // Arrange
        ConfigSectionDefinition def = new ConfigSectionDefinition();
        def.setSectionKey("test-section");

        Rule ruleDef = new Rule();
        ruleDef.setRuleKey("rule-1");
        ruleDef.setDisplayName("base");

        ConfigSectionRule baseRule = new ConfigSectionRule();
        baseRule.setRule(ruleDef);

        ConfigurationSection baseSection = new ConfigurationSection();
        baseSection.setSectionDefinition(def);
        baseSection.setRules(List.of(baseRule));
        baseVersion.setConfigurationSections(List.of(baseSection));

        Rule overrideRuleDef = new Rule();
        overrideRuleDef.setRuleKey("rule-1");
        overrideRuleDef.setDisplayName("override");

        ConfigSectionRule overrideRule = new ConfigSectionRule();
        overrideRule.setRule(overrideRuleDef);

        Rule newRuleDef = new Rule();
        newRuleDef.setRuleKey("rule-2");
        ConfigSectionRule newRule = new ConfigSectionRule();
        newRule.setRule(newRuleDef);

        ConfigurationSection overrideSection = new ConfigurationSection();
        overrideSection.setSectionDefinition(def);
        overrideSection.setOverrideMode(OverrideModeType.MERGE);
        overrideSection.setRules(List.of(overrideRule, newRule));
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
        assertEquals(2, resultSection.getRules().size());
        assertSame(ruleDef, resultRule.getRule());
        assertSame(newRuleDef, resultSection.getRules().get(1).getRule());
        assertSame(baseSection, baseVersion.getConfigurationSections().get(0));
        assertSame(ruleDef, baseRule.getRule());
    }

    @Test
    void testMergeConfiguration_Append() throws Exception {
        // Arrange
        ConfigSectionDefinition def = new ConfigSectionDefinition();
        def.setSectionKey("test-section");

        Rule rule1 = new Rule();
        rule1.setRuleKey("rule-1");
        ConfigSectionRule baseRule1 = new ConfigSectionRule();
        baseRule1.setRule(rule1);
        baseRule1.setSortOrder(1);

        ConfigurationSection baseSection = new ConfigurationSection();
        baseSection.setSectionDefinition(def);
        baseSection.setRules(List.of(baseRule1));
        baseVersion.setConfigurationSections(List.of(baseSection));

        Rule rule2 = new Rule();
        rule2.setRuleKey("rule-2");
        ConfigSectionRule overrideRule2 = new ConfigSectionRule();
        overrideRule2.setRule(rule2);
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
        assertEquals("rule-1", resultSection.getRules().get(0).getRule().getRuleKey());
        assertEquals("rule-2", resultSection.getRules().get(1).getRule().getRuleKey());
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
        var mapped = new nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion();
        mapped.setChangeSummary("café 東京");
        String json = objectMapper.writeValueAsString(mapped);
        String checksum = checksum(json);
        ConfigurationPayload cachedPayload = payload(json, "1.0.0");

        when(configurationVersionDao.findEffective(
                deviceType, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(cv));
        when(configurationVersionDao.findEffective(deviceType, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationVersionMapper.mapEffectiveConfiguration(cv)).thenReturn(mapped);
        when(configurationPayloadDao.findByChecksum(checksum)).thenReturn(Optional.of(cachedPayload));

        // Act
        ConfigurationPayload result =
                configurationService.getEffectiveConfigurationPayload(deviceType, organization);

        // Assert
        assertSame(cachedPayload, result);
        verify(configurationVersionMapper).mapEffectiveConfiguration(cv);
        verify(configurationPayloadDao).findByChecksum(checksum);
        verify(configurationPayloadDao, never()).insertIfAbsent(any(), any(), any());
    }

    @Test
    void effectivePayloadUsesRequestedOrganizationsPublishedVersion() throws Exception {
        DeviceType device = new DeviceType();
        Organization first = new Organization();
        first.setId(1L);
        Organization second = new Organization();
        second.setId(2L);
        ConfigurationVersion firstVersion = new ConfigurationVersion();
        firstVersion.setId(10L);
        ConfigurationVersion secondVersion = new ConfigurationVersion();
        secondVersion.setId(20L);
        var firstMapped = new nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion();
        firstMapped.setChangeSummary("first");
        var secondMapped = new nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion();
        secondMapped.setChangeSummary("second");
        String firstJson = objectMapper.writeValueAsString(firstMapped);
        String secondJson = objectMapper.writeValueAsString(secondMapped);
        ConfigurationPayload firstPayload = payload(firstJson, "1.0.0");
        ConfigurationPayload secondPayload = payload(secondJson, "1.0.0");
        when(configurationVersionDao.findEffective(device, first, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(firstVersion));
        when(configurationVersionDao.findEffective(device, second, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(secondVersion));
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationVersionMapper.mapEffectiveConfiguration(firstVersion)).thenReturn(firstMapped);
        when(configurationVersionMapper.mapEffectiveConfiguration(secondVersion)).thenReturn(secondMapped);
        when(configurationPayloadDao.findByChecksum(checksum(firstJson))).thenReturn(Optional.of(firstPayload));
        when(configurationPayloadDao.findByChecksum(checksum(secondJson))).thenReturn(Optional.of(secondPayload));

        assertSame(firstPayload, configurationService.getEffectiveConfigurationPayload(device, first));
        assertSame(secondPayload, configurationService.getEffectiveConfigurationPayload(device, second));
        verify(configurationVersionMapper).mapEffectiveConfiguration(firstVersion);
        verify(configurationVersionMapper).mapEffectiveConfiguration(secondVersion);
    }

    @Test
    void pinnedPayloadRemainsUnchangedWhenEffectiveVersionChanges() throws Exception {
        DeviceType device = new DeviceType();
        Organization organization = new Organization();
        ConfigurationVersion oldVersion = new ConfigurationVersion();
        ConfigurationVersion newVersion = new ConfigurationVersion();
        var oldMapped = new nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion();
        oldMapped.setChangeSummary("original");
        var newMapped = new nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion();
        newMapped.setChangeSummary("updated");
        String oldJson = objectMapper.writeValueAsString(oldMapped);
        String newJson = objectMapper.writeValueAsString(newMapped);
        ConfigurationPayload oldPayload = payload(oldJson, "1.0.0");
        oldPayload.setId(41L);
        ConfigurationPayload newPayload = payload(newJson, "1.0.0");
        newPayload.setId(42L);
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationVersionDao.findEffective(device, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(oldVersion), Optional.of(newVersion));
        when(configurationVersionMapper.mapEffectiveConfiguration(oldVersion)).thenReturn(oldMapped);
        when(configurationVersionMapper.mapEffectiveConfiguration(newVersion)).thenReturn(newMapped);
        when(configurationPayloadDao.findByChecksum(checksum(oldJson))).thenReturn(Optional.of(oldPayload));
        when(configurationPayloadDao.findByChecksum(checksum(newJson))).thenReturn(Optional.of(newPayload));
        when(configurationPayloadDao.find(41L)).thenReturn(Optional.of(oldPayload));

        ConfigurationPayload pinned = configurationService.getEffectiveConfigurationPayload(device, organization);
        assertSame(newPayload, configurationService.getEffectiveConfigurationPayload(device, organization));
        assertEquals(oldJson, configurationService.getConfigurationPayloadById(pinned.getId()).getPayload());
        assertNotEquals(oldJson, newPayload.getPayload());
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
        var mapped = new nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion();
        String json = objectMapper.writeValueAsString(mapped);
        String checksum = checksum(json);
        ConfigurationPayload inserted = payload(json, "1.0.0");
        when(configurationVersionMapper.mapEffectiveConfiguration(any()))
                .thenReturn(mapped);
        when(configurationPayloadDao.findByChecksum(checksum)).thenReturn(Optional.empty());
        when(configurationPayloadDao.insertIfAbsent(json, "1.0.0", checksum)).thenReturn(inserted);

        // Act
        ConfigurationPayload result =
                configurationService.getEffectiveConfigurationPayload(deviceType, organization);

        // Assert
        assertSame(inserted, result);
        verify(configurationVersionMapper).mapEffectiveConfiguration(cv);
        verify(configurationPayloadDao).findByChecksum(checksum);
        verify(configurationPayloadDao).insertIfAbsent(json, "1.0.0", checksum);
    }

    @Test
    void rejectsCachedPayloadWithDifferentJsonOrSchema() throws Exception {
        DeviceType device = new DeviceType();
        Organization organization = new Organization();
        ConfigurationVersion version = new ConfigurationVersion();
        var mapped = new nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion();
        String json = objectMapper.writeValueAsString(mapped);
        String checksum = checksum(json);
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationVersionDao.findEffective(device, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(version));
        when(configurationVersionMapper.mapEffectiveConfiguration(version)).thenReturn(mapped);
        when(configurationPayloadDao.findByChecksum(checksum))
                .thenReturn(Optional.of(payload("different", "1.0.0")))
                .thenReturn(Optional.of(payload(json, "2.0.0")));

        assertThrows(IllegalStateException.class,
                () -> configurationService.getEffectiveConfigurationPayload(device, organization));
        assertThrows(IllegalStateException.class,
                () -> configurationService.getEffectiveConfigurationPayload(device, organization));
        verify(configurationPayloadDao, never()).insertIfAbsent(any(), any(), any());
    }

    @Test
    void rejectsConflictingPayloadReturnedByInsertIfAbsent() throws Exception {
        DeviceType device = new DeviceType();
        Organization organization = new Organization();
        ConfigurationVersion version = new ConfigurationVersion();
        var mapped = new nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion();
        String json = objectMapper.writeValueAsString(mapped);
        String checksum = checksum(json);
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationVersionDao.findEffective(device, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(version));
        when(configurationVersionMapper.mapEffectiveConfiguration(version)).thenReturn(mapped);
        when(configurationPayloadDao.findByChecksum(checksum)).thenReturn(Optional.empty());
        when(configurationPayloadDao.insertIfAbsent(json, "1.0.0", checksum))
                .thenReturn(payload("different", "1.0.0"));

        assertThrows(IllegalStateException.class,
                () -> configurationService.getEffectiveConfigurationPayload(device, organization));
    }

    @Test
    void missingConfigurationDoesNotAccessPayloadCache() {
        DeviceType device = new DeviceType();
        device.setDeviceFamily(new DeviceFamily());
        Organization organization = new Organization();
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationVersionDao.findEffective(device, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> configurationService.getEffectiveConfigurationPayload(device, organization));
        verify(configurationVersionMapper, never()).mapEffectiveConfiguration(any());
        verify(configurationPayloadDao, never()).findByChecksum(any());
        verify(configurationPayloadDao, never()).insertIfAbsent(any(), any(), any());
    }

    @Test
    void typeVersionsTakePrecedenceInBothScopes() throws Exception {
        DeviceType device = new DeviceType();
        device.setDeviceFamily(new DeviceFamily());
        Organization org = new Organization();
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.of(baseVersion));
        when(configurationVersionDao.findEffective(device, org, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(overrideVersion));
        var result = configurationService.createEffectiveConfigurationVersion(device, org);
        assertEquals(List.of(overrideVersion, baseVersion), result.getSourceConfigurations());
        verify(configurationVersionDao, never()).findEffectiveForFamily(any(), any(), any());
    }

    @Test
    void globalFamilyFallsBackAndMergesWithOrganizationType() throws Exception {
        DeviceType device = new DeviceType();
        DeviceFamily family = new DeviceFamily();
        device.setDeviceFamily(family);
        Organization org = new Organization();
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationVersionDao.findEffectiveForFamily(family, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.of(baseVersion));
        when(configurationVersionDao.findEffective(device, org, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(overrideVersion));
        var result = configurationService.createEffectiveConfigurationVersion(device, org);
        assertEquals(List.of(overrideVersion, baseVersion), result.getSourceConfigurations());
        verify(configurationVersionDao, never()).findEffectiveForFamily(family, org, ConfigSetScopeType.ORGANIZATION);
    }

    @Test
    void organizationFamilyFallsBackAndMergesWithGlobalType() throws Exception {
        DeviceType device = new DeviceType();
        DeviceFamily family = new DeviceFamily();
        device.setDeviceFamily(family);
        Organization org = new Organization();
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.of(baseVersion));
        when(configurationVersionDao.findEffective(device, org, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.empty());
        when(configurationVersionDao.findEffectiveForFamily(family, org, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(overrideVersion));
        var result = configurationService.createEffectiveConfigurationVersion(device, org);
        assertEquals(List.of(overrideVersion, baseVersion), result.getSourceConfigurations());
        verify(configurationVersionDao, never()).findEffectiveForFamily(family, null, ConfigSetScopeType.GLOBAL);
    }

    @Test
    void familyOnlyConfigurationIsResolved() throws Exception {
        DeviceType device = new DeviceType();
        DeviceFamily family = new DeviceFamily();
        device.setDeviceFamily(family);
        Organization org = new Organization();
        when(configurationVersionDao.findEffectiveForFamily(family, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationVersionDao.findEffectiveForFamily(family, org, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(overrideVersion));
        assertSame(overrideVersion, configurationService.createEffectiveConfigurationVersion(device, org));
        assertEquals(List.of(overrideVersion), overrideVersion.getSourceConfigurations());
        verify(configurationVersionDao).findEffectiveForFamily(family, null, ConfigSetScopeType.GLOBAL);
    }

    @Test
    void absentFamilySkipsFallback() {
        DeviceType device = new DeviceType();
        assertThrows(NotFoundException.class,
                () -> configurationService.createEffectiveConfigurationVersion(device, new Organization()));
        verify(configurationVersionDao, never()).findEffectiveForFamily(any(), any(), any());
    }

    @Test
    void duplicateLookupErrorsPropagate() {
        DeviceType device = new DeviceType();
        DeviceFamily family = new DeviceFamily();
        device.setDeviceFamily(family);
        IllegalStateException error = new IllegalStateException("duplicate");
        when(configurationVersionDao.findEffectiveForFamily(family, null, ConfigSetScopeType.GLOBAL))
                .thenThrow(error);
        assertSame(error, assertThrows(IllegalStateException.class,
                () -> configurationService.createEffectiveConfigurationVersion(device, new Organization())));
    }

    @Test
    void lookupPayloadByIdReturnsStoredEntity() throws Exception {
        ConfigurationPayload stored = payload("{\"x\":1}", "1.0.0");
        when(configurationPayloadDao.find(42L)).thenReturn(Optional.of(stored));
        assertSame(stored, configurationService.getConfigurationPayloadById(42L));
        verify(configurationPayloadDao).find(42L);
    }

    @Test
    void lookupPayloadByIdReportsMissingId() {
        when(configurationPayloadDao.find(42L)).thenReturn(Optional.empty());
        NotFoundException error = assertThrows(NotFoundException.class,
                () -> configurationService.getConfigurationPayloadById(42L));
        assertEquals("Configuration payload not found: 42", error.getMessage());
    }

    private static String checksum(String json) throws Exception {
        return Base64.getEncoder().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8)));
    }

    private static ConfigurationPayload payload(String json, String schemaVersion) {
        ConfigurationPayload payload = new ConfigurationPayload();
        payload.setPayload(json);
        payload.setSchemaVersion(schemaVersion);
        return payload;
    }
}
