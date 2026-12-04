package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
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
import nl.saxion.e6.recondition.mapping.SourceConfigurationMapper;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.service.dto.SourceConfiguration;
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
    @Mock
    private SourceConfigurationMapper sourceConfigurationMapper;

    @InjectMocks
    private ConfigurationService configurationService;

    private ConfigurationVersion baseVersion;
    private ConfigurationVersion overrideVersion;

    @BeforeEach
    void setUp() {
        baseVersion = new ConfigurationVersion();
        overrideVersion = new ConfigurationVersion();
        org.mockito.Mockito.lenient().when(sourceConfigurationMapper.map(any())).thenAnswer(invocation -> {
            ConfigurationVersion version = invocation.getArgument(0);
            return new SourceConfiguration(version.getId(), version.getVersionNumber(), 7L, "name", ConfigSetScopeType.ORGANIZATION, "Acme");
        });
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

        ConfigurationVersion cv = validVersion();
        cv.setId(100L);
        String json = snapshotJson(cv);
        String checksum = checksum(json);
        ConfigurationPayload cachedPayload = payload(json, "1.0.0");

        when(configurationVersionDao.findEffective(
                deviceType, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(cv));
        when(configurationVersionDao.findEffective(deviceType, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationPayloadDao.findByChecksum(checksum)).thenReturn(Optional.of(cachedPayload));

        // Act
        ConfigurationPayload result =
                configurationService.getEffectiveConfigurationPayload(deviceType, organization);

        // Assert
        assertSame(cachedPayload, result);
        verify(sourceConfigurationMapper).map(cv);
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
        ConfigurationVersion firstVersion = validVersion();
        firstVersion.setId(10L);
        ConfigurationVersion secondVersion = validVersion();
        secondVersion.setId(20L);
        String firstJson = snapshotJson(firstVersion);
        String secondJson = snapshotJson(secondVersion);
        ConfigurationPayload firstPayload = payload(firstJson, "1.0.0");
        ConfigurationPayload secondPayload = payload(secondJson, "1.0.0");
        when(configurationVersionDao.findEffective(device, first, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(firstVersion));
        when(configurationVersionDao.findEffective(device, second, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(secondVersion));
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationPayloadDao.findByChecksum(checksum(firstJson))).thenReturn(Optional.of(firstPayload));
        when(configurationPayloadDao.findByChecksum(checksum(secondJson))).thenReturn(Optional.of(secondPayload));

        assertSame(firstPayload, configurationService.getEffectiveConfigurationPayload(device, first));
        assertSame(secondPayload, configurationService.getEffectiveConfigurationPayload(device, second));
        verify(sourceConfigurationMapper).map(firstVersion);
        verify(sourceConfigurationMapper).map(secondVersion);
    }

    @Test
    void pinnedPayloadRemainsUnchangedWhenEffectiveVersionChanges() throws Exception {
        DeviceType device = new DeviceType();
        Organization organization = new Organization();
        ConfigurationVersion oldVersion = validVersion();
        ConfigurationVersion newVersion = validVersion();
        newVersion.setId(20L);
        String oldJson = snapshotJson(oldVersion);
        String newJson = snapshotJson(newVersion);
        ConfigurationPayload oldPayload = payload(oldJson, "1.0.0");
        oldPayload.setId(41L);
        ConfigurationPayload newPayload = payload(newJson, "1.0.0");
        newPayload.setId(42L);
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationVersionDao.findEffective(device, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(oldVersion), Optional.of(newVersion));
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

        ConfigurationVersion cv = validVersion();
        cv.setId(100L);

        when(configurationVersionDao.findEffective(
                deviceType, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(cv));
        when(configurationVersionDao.findEffective(deviceType, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        String json = snapshotJson(cv);
        String checksum = checksum(json);
        ConfigurationPayload inserted = payload(json, "1.0.0");
        when(configurationPayloadDao.findByChecksum(checksum)).thenReturn(Optional.empty());
        when(configurationPayloadDao.insertIfAbsent(json, "1.0.0", checksum)).thenReturn(inserted);

        // Act
        ConfigurationPayload result =
                configurationService.getEffectiveConfigurationPayload(deviceType, organization);

        // Assert
        assertSame(inserted, result);
        verify(sourceConfigurationMapper).map(cv);
        verify(configurationPayloadDao).findByChecksum(checksum);
        verify(configurationPayloadDao).insertIfAbsent(json, "1.0.0", checksum);
    }

    @Test
    void rejectsCachedPayloadWithDifferentJsonOrSchema() throws Exception {
        DeviceType device = new DeviceType();
        Organization organization = new Organization();
        ConfigurationVersion version = validVersion();
        String json = snapshotJson(version);
        String checksum = checksum(json);
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationVersionDao.findEffective(device, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(version));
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
        ConfigurationVersion version = validVersion();
        String json = snapshotJson(version);
        String checksum = checksum(json);
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty());
        when(configurationVersionDao.findEffective(device, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(version));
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
        verify(sourceConfigurationMapper, never()).map(any());
        verify(configurationPayloadDao, never()).findByChecksum(any());
        verify(configurationPayloadDao, never()).insertIfAbsent(any(), any(), any());
    }

    @Test
    void rejectsOrganizationModesRequiringMissingGlobalSection() {
        DeviceType device = new DeviceType();
        Organization org = new Organization();
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setSectionKey("organization-only");
        ConfigurationSection section = new ConfigurationSection();
        section.setSectionDefinition(definition);
        overrideVersion.setConfigurationSections(List.of(section));
        when(configurationVersionDao.findEffective(device, org, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(overrideVersion));
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty(), Optional.of(baseVersion), Optional.empty(),
                        Optional.of(baseVersion), Optional.empty(), Optional.of(baseVersion),
                        Optional.empty(), Optional.of(baseVersion));

        for (OverrideModeType mode : List.of(OverrideModeType.INHERIT, OverrideModeType.MERGE,
                OverrideModeType.APPEND, OverrideModeType.LOCKED)) {
            section.setOverrideMode(mode);
            for (int i = 0; i < 2; i++) {
                var error = assertThrows(IllegalArgumentException.class,
                        () -> configurationService.getEffectiveConfigurationPayload(device, org));
                assertEquals("Organization section 'organization-only' with mode " + mode
                        + " requires a matching global section", error.getMessage());
            }
        }
        verify(configurationPayloadDao, never()).findByChecksum(any());
        verify(configurationPayloadDao, never()).insertIfAbsent(any(), any(), any());
    }

    @Test
    void organizationReplaceWorksWithoutMatchingGlobalSection() throws Exception {
        DeviceType device = new DeviceType();
        Organization org = new Organization();
        ConfigurationSection section = new ConfigurationSection();
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setSectionKey("organization-only");
        section.setSectionDefinition(definition);
        section.setOverrideMode(OverrideModeType.REPLACE);
        overrideVersion.setConfigurationSections(List.of(section));
        when(configurationVersionDao.findEffective(device, org, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(overrideVersion));
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.empty(), Optional.of(baseVersion));

        assertSame(overrideVersion, configurationService.createEffectiveConfigurationVersion(device, org));
        assertEquals("organization-only", configurationService.createEffectiveConfigurationVersion(device, org)
                .getConfigurationSections().get(0).getSectionDefinition().getSectionKey());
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
        var result = configurationService.resolveEffectiveConfiguration(device, org);
        assertEquals(List.of(overrideVersion, baseVersion), result.sources());
        assertEquals(result.sources(), configurationService.resolveEffectiveConfiguration(device, org).sources());
        assertThrows(UnsupportedOperationException.class, () -> result.sources().add(baseVersion));
        verify(configurationVersionDao, never()).findEffectiveForFamily(any(), any(), any());
    }

    @Test
    void mergeSortsNullSectionAndRuleOrdersLast() throws Exception {
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setSectionKey("shared");
        Rule firstRule = new Rule();
        firstRule.setRuleKey("first");
        ConfigSectionRule unorderedRule = new ConfigSectionRule();
        unorderedRule.setRule(firstRule);
        unorderedRule.setSortOrder(null);
        ConfigurationSection base = new ConfigurationSection();
        base.setSectionDefinition(definition);
        base.setSortOrder(null);
        base.setRules(List.of(unorderedRule));
        baseVersion.setConfigurationSections(List.of(base));

        Rule secondRule = new Rule();
        secondRule.setRuleKey("second");
        ConfigSectionRule orderedRule = new ConfigSectionRule();
        orderedRule.setRule(secondRule);
        orderedRule.setSortOrder(1);
        ConfigurationSection override = new ConfigurationSection();
        override.setSectionDefinition(definition);
        override.setOverrideMode(OverrideModeType.APPEND);
        override.setRules(List.of(orderedRule));
        ConfigSectionDefinition otherDefinition = new ConfigSectionDefinition();
        otherDefinition.setSectionKey("other");
        ConfigurationSection orderedSection = new ConfigurationSection();
        orderedSection.setSectionDefinition(otherDefinition);
        orderedSection.setSortOrder(1);
        overrideVersion.setConfigurationSections(List.of(override, orderedSection));

        DeviceType device = new DeviceType();
        Organization org = new Organization();
        when(configurationVersionDao.findEffective(device, org, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(overrideVersion));
        when(configurationVersionDao.findEffective(device, null, ConfigSetScopeType.GLOBAL))
                .thenReturn(Optional.of(baseVersion));
        var result = configurationService.resolveEffectiveConfiguration(device, org);
        assertEquals("other", result.version().getConfigurationSections().get(0).getSectionDefinition().getSectionKey());
        var rules = result.version().getConfigurationSections().get(1).getRules();
        assertEquals(List.of("second", "first"), rules.stream().map(r -> r.getRule().getRuleKey()).toList());
        assertSame(unorderedRule, base.getRules().get(0));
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
        var result = configurationService.resolveEffectiveConfiguration(device, org);
        assertEquals(List.of(overrideVersion, baseVersion), result.sources());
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
        var result = configurationService.resolveEffectiveConfiguration(device, org);
        assertEquals(List.of(overrideVersion, baseVersion), result.sources());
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
        var result = configurationService.resolveEffectiveConfiguration(device, org);
        assertSame(overrideVersion, result.version());
        assertEquals(List.of(overrideVersion), result.sources());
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
        Organization org = new Organization();
        IllegalStateException error = new IllegalStateException("duplicate");
        when(configurationVersionDao.findEffectiveForFamily(family, org, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.empty());
        when(configurationVersionDao.findEffectiveForFamily(family, null, ConfigSetScopeType.GLOBAL))
                .thenThrow(error);
        assertSame(error, assertThrows(IllegalStateException.class,
                () -> configurationService.createEffectiveConfigurationVersion(device, org)));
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

    private String snapshotJson(ConfigurationVersion version) throws Exception {
        var mapper = org.mapstruct.factory.Mappers.getMapper(
                nl.saxion.e6.recondition.mapping.DomainWorkflowConfigMapper.class);
        var snapshot = new nl.saxion.e6.recondition.service.dto.EffectiveConfiguration(
                mapper.toWorkflowConfig(version),
                List.of(new SourceConfiguration(version.getId(), version.getVersionNumber(), 7L, "name", ConfigSetScopeType.ORGANIZATION, "Acme")));
        return objectMapper.writer().with(com.fasterxml.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .writeValueAsString(snapshot);
    }

    @Test
    void workflowSnapshotRoundTripsAndReusesIdentity() throws Exception {
        DeviceType device = new DeviceType();
        Organization organization = new Organization();
        ConfigurationVersion version = validVersion();
        when(configurationVersionDao.findEffective(device, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(version));
        when(sourceConfigurationMapper.map(version)).thenReturn(
                new SourceConfiguration(10L, 1, 7L, "café", ConfigSetScopeType.ORGANIZATION, "Acme"));
        when(configurationPayloadDao.insertIfAbsent(any(), any(), any())).thenAnswer(invocation -> {
            ConfigurationPayload created = payload(invocation.getArgument(0), invocation.getArgument(1));
            created.setId(42L);
            return created;
        });
        ConfigurationPayload first = configurationService.getEffectiveConfigurationPayload(device, organization);
        var snapshot = objectMapper.readValue(first.getPayload(),
                nl.saxion.e6.recondition.service.dto.EffectiveConfiguration.class);
        var json = objectMapper.readTree(first.getPayload());
        assertEquals(3, json.get("workflowConfig").size());
        org.junit.jupiter.api.Assertions.assertFalse(json.get("workflowConfig").has("versionNumber"));
        assertEquals("1.0.0", json.get("workflowConfig").get("schemaVersion").asText());
        assertEquals(1, json.get("sourceConfigurations").get(0).get("versionNumber").asInt());
        assertEquals(10L, snapshot.sourceConfigurations().getFirst().versionId());
        assertEquals("inspect", snapshot.workflowConfig().sections().getFirst().sectionKey());
        assertEquals("café", snapshot.sourceConfigurations().getFirst().displayName());
        var apiSnapshot = objectMapper.readValue(first.getPayload(),
                nl.saxion.e6.recondition.api.v1.model.EffectiveConfiguration.class);
        assertEquals("inspect", apiSnapshot.getWorkflowConfig().getSections().getFirst().getSectionKey());
        assertEquals("check", apiSnapshot.getWorkflowConfig().getSections().getFirst().getRules().getFirst().getRuleKey());
        assertEquals("café", apiSnapshot.getSourceConfigurations().getFirst().getDisplayName());
        when(configurationPayloadDao.findByChecksum(checksum(first.getPayload()))).thenReturn(Optional.of(first));
        assertSame(first, configurationService.getEffectiveConfigurationPayload(device, organization));
        verify(configurationPayloadDao).insertIfAbsent(first.getPayload(), "1.0.0", checksum(first.getPayload()));
        version.setVersionNumber(99);
        assertEquals(1, objectMapper.readValue(first.getPayload(),
                nl.saxion.e6.recondition.service.dto.EffectiveConfiguration.class)
                .sourceConfigurations().getFirst().versionNumber());
    }

    @Test
    void metadataMapKeysAreSerializedInCanonicalOrder() throws Exception {
        DeviceType device = new DeviceType();
        Organization organization = new Organization();
        ConfigurationVersion version = validVersion();
        Rule rule = version.getConfigurationSections().getFirst().getRules().getFirst().getRule();
        rule.setPhotoRequired(nl.saxion.e6.recondition.domain.PhotoRequiredType.NO);
        rule.setFixable(true);
        rule.setCorrectiveAction("repair");
        when(configurationVersionDao.findEffective(device, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(version));
        when(configurationPayloadDao.insertIfAbsent(any(), any(), any())).thenAnswer(invocation ->
                payload(invocation.getArgument(0), invocation.getArgument(1)));
        ConfigurationPayload first = configurationService.getEffectiveConfigurationPayload(device, organization);
        ConfigurationPayload second = configurationService.getEffectiveConfigurationPayload(device, organization);
        assertEquals(first.getPayload(), second.getPayload());
        org.junit.jupiter.api.Assertions.assertTrue(first.getPayload().contains(
                "\"correctiveAction\":\"repair\""));
        org.junit.jupiter.api.Assertions.assertTrue(first.getPayload().contains("\"fixable\":true"));
        org.junit.jupiter.api.Assertions.assertTrue(first.getPayload().contains("\"photoRequired\":\"NO\""));
        org.junit.jupiter.api.Assertions.assertFalse(first.getPayload().contains("\"metadata\""));
        verify(configurationPayloadDao, org.mockito.Mockito.times(2)).findByChecksum(checksum(first.getPayload()));
    }

    @Test
    void invalidMergedConfigurationNeverAccessesPayloadDao() {
        DeviceType device = new DeviceType();
        Organization organization = new Organization();
        when(configurationVersionDao.findEffective(device, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(new ConfigurationVersion()));
        assertThrows(IllegalArgumentException.class,
                () -> configurationService.getEffectiveConfigurationPayload(device, organization));
        verify(configurationPayloadDao, never()).findByChecksum(any());
        verify(configurationPayloadDao, never()).insertIfAbsent(any(), any(), any());
    }

    @Test
    void invalidSourceDescriptionsNeverAccessPayloadDao() {
        DeviceType device = new DeviceType();
        Organization organization = new Organization();
        ConfigurationVersion version = validVersion();
        when(configurationVersionDao.findEffective(device, organization, ConfigSetScopeType.ORGANIZATION))
                .thenReturn(Optional.of(version));
        for (SourceConfiguration source : List.of(
                new SourceConfiguration(10L, 0, 7L, "name", ConfigSetScopeType.ORGANIZATION, "Acme"),
                new SourceConfiguration(10L, 1, 0L, "name", ConfigSetScopeType.ORGANIZATION, "Acme"),
                new SourceConfiguration(10L, 1, 7L, " ", ConfigSetScopeType.ORGANIZATION, "Acme"),
                new SourceConfiguration(0L, 1, 7L, "name", ConfigSetScopeType.ORGANIZATION, "Acme"))) {
            when(sourceConfigurationMapper.map(version)).thenReturn(source);
            assertThrows(IllegalArgumentException.class,
                    () -> configurationService.getEffectiveConfigurationPayload(device, organization));
        }
        verify(configurationPayloadDao, never()).findByChecksum(any());
        verify(configurationPayloadDao, never()).insertIfAbsent(any(), any(), any());
    }

    private ConfigurationVersion validVersion() {
        ConfigurationVersion version = new ConfigurationVersion();
        version.setId(10L);
        version.setVersionNumber(1);
        version.setSchemaVersion("1.0.0");
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setSectionKey("inspect");
        definition.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.INSPECTION);
        Rule rule = new Rule();
        rule.setRuleKey("check");
        ConfigSectionRule link = new ConfigSectionRule();
        link.setRule(rule);
        ConfigurationSection section = new ConfigurationSection();
        section.setSectionDefinition(definition);
        section.setRules(List.of(link));
        version.setConfigurationSections(List.of(section));
        return version;
    }

    private static ConfigurationPayload payload(String json, String schemaVersion) {
        ConfigurationPayload payload = new ConfigurationPayload();
        payload.setPayload(json);
        payload.setSchemaVersion(schemaVersion);
        return payload;
    }
}
