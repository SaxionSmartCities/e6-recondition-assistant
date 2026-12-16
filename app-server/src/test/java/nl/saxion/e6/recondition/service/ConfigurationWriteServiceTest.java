package nl.saxion.e6.recondition.service;

import jakarta.persistence.OptimisticLockException;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.service.dto.SectionWriteRequest;
import nl.saxion.e6.recondition.service.dto.RuleWriteRequest;
import nl.saxion.e6.recondition.repository.RuleDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.DeviceFamilyDao;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import nl.saxion.e6.recondition.repository.ConfigSectionDefinitionDao;
import nl.saxion.e6.recondition.repository.ConfigurationSectionDao;
import nl.saxion.e6.recondition.repository.ConfigSectionRuleDao;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.Rule;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.RiskCharacteristicDao;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristic;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.math.BigDecimal;
import nl.saxion.e6.recondition.service.dto.SectionRuleWrite;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfigurationWriteServiceTest {
    @Mock
    DeviceTypeDao deviceTypes;
    @Mock
    DeviceFamilyDao deviceFamilies;
    @Mock
    OrganizationDao organizations;
    @Mock
    ConfigSectionDefinitionDao definitions;
    @Mock
    ConfigurationSetDao sets;
    @Mock
    ConfigurationVersionDao versions;
    @Mock
    ConfigurationSectionDao sections;
    @Mock
    ConfigSectionRuleDao links;
    @Mock
    RuleDao ruleDao;
    @Mock
    RiskCharacteristicDao riskCharacteristics;
    @Mock
    SecurityIdentity identity;
    @Mock
    PublishedAssignmentValidator assignmentValidator;
    @Mock
    PublicationImpactService publicationImpact;
    @InjectMocks
    ConfigurationWriteService service;

    @BeforeEach
    void setUp() throws Exception {
        ConfigurationAuthorization authorization = new ConfigurationAuthorization();
        var identityField = ConfigurationAuthorization.class.getDeclaredField("identity");
        identityField.setAccessible(true);
        identityField.set(authorization, identity);
        var authorizationField = ConfigurationWriteService.class.getDeclaredField("authorization");
        authorizationField.setAccessible(true);
        authorizationField.set(service, authorization);
    }

    private User activeUser() {
        User user = new User();
        user.setStatus(UserStatusType.ACTIVE);
        when(identity.getRealUser()).thenReturn(user);
        return user;
    }

    private void admin() {
        activeUser().setRoles(Set.of("ADMINISTRATOR"));
    }

    private Organization organization(long id, String managedId) {
        Organization org = new Organization();
        org.setId(id);
        org.setManagedId(managedId);
        return org;
    }

    private ConfigurationSet organizationSet() {
        ConfigurationSet set = new ConfigurationSet();
        set.setId(5L);
        set.setScopeType(ConfigSetScopeType.ORGANIZATION);
        set.setOrganization(organization(2, "org"));
        set.setDisplayName("old");
        return set;
    }

    @Test
    void duplicateFamilySetConflicts() {
        admin();
        DeviceFamily family = new DeviceFamily();
        family.setId(10L);
        when(deviceFamilies.findForUpdate(10L)).thenReturn(Optional.of(family));
        when(sets.familyExists(10L, null, ConfigSetScopeType.GLOBAL)).thenReturn(false, true);
        service.createConfigurationSet(null, 10L, null, ConfigSetScopeType.GLOBAL, "first");
        assertEquals(409, assertThrows(ClientErrorException.class,
                () -> service.createConfigurationSet(null, 10L, null, ConfigSetScopeType.GLOBAL, "second")).getResponse().getStatus());
        verify(sets).save(any(ConfigurationSet.class));
    }

    @Test
    void updatesOnlyTheRelevantDraftSettingIncludingFalse() {
        admin();
        ConfigurationSet set = organizationSet();
        set.setDeviceFamily(new DeviceFamily());
        ConfigurationVersion draft = new ConfigurationVersion();
        draft.setId(7L);
        draft.setVersionNumber(3);
        draft.setConfigurationSet(set);
        draft.setStatus(ConfigVersionStateType.DRAFT);
        when(versions.findForUpdate(7L)).thenReturn(Optional.of(draft));
        var result = service.updateVersionSettings(7L, 0, false, null);
        assertFalse(draft.getFamilyOnlyStart());
        assertEquals(7L, result.id());
        assertEquals(0, result.recordVersion());
        set.setDeviceFamily(null);
        set.setDeviceType(new DeviceType());
        service.updateVersionSettings(7L, 0, null, false);
        assertFalse(draft.getTypeUsesFamily());
        verify(versions, org.mockito.Mockito.times(2)).flush();
    }

    @Test
    void rejectsInvalidStaleUnauthorizedAndNonDraftSettings() {
        assertThrows(BadRequestException.class, () -> service.updateVersionSettings(null, 0, false, null));
        assertThrows(BadRequestException.class, () -> service.updateVersionSettings(7L, -1, false, null));
        assertThrows(BadRequestException.class, () -> service.updateVersionSettings(7L, 0, null, null));
        assertThrows(BadRequestException.class, () -> service.updateVersionSettings(7L, 0, false, false));
        User user = activeUser();
        ConfigurationSet set = organizationSet();
        set.setDeviceFamily(new DeviceFamily());
        ConfigurationVersion draft = new ConfigurationVersion();
        draft.setConfigurationSet(set);
        draft.setStatus(ConfigVersionStateType.DRAFT);
        when(versions.findForUpdate(7L)).thenReturn(Optional.of(draft));
        assertThrows(ForbiddenException.class, () -> service.updateVersionSettings(7L, 0, false, null));
        user.setRoles(Set.of("ADMINISTRATOR"));
        assertEquals(409, assertThrows(ClientErrorException.class,
                () -> service.updateVersionSettings(7L, 1, false, null)).getResponse().getStatus());
        assertThrows(BadRequestException.class, () -> service.updateVersionSettings(7L, 0, null, false));
        draft.setStatus(ConfigVersionStateType.PUBLISHED);
        assertEquals(409, assertThrows(ClientErrorException.class,
                () -> service.updateVersionSettings(7L, 0, false, null)).getResponse().getStatus());
        verify(versions, never()).flush();
    }

    @Test
    void settingsFlushOptimisticConflictIsTranslated() {
        admin();
        ConfigurationSet set = organizationSet();
        set.setDeviceType(new DeviceType());
        ConfigurationVersion draft = new ConfigurationVersion();
        draft.setConfigurationSet(set);
        draft.setStatus(ConfigVersionStateType.DRAFT);
        when(versions.findForUpdate(7L)).thenReturn(Optional.of(draft));
        doThrow(new OptimisticLockException()).when(versions).flush();
        assertEquals(409, assertThrows(ClientErrorException.class,
                () -> service.updateVersionSettings(7L, 0, null, false)).getResponse().getStatus());
    }

    @Test
    void unauthorizedAuthorCannotCreateFamilySet() {
        activeUser();
        assertThrows(ForbiddenException.class,
                () -> service.createConfigurationSet(null, 10L, null, ConfigSetScopeType.GLOBAL, "family"));
        verifyNoInteractions(deviceFamilies, sets);
    }

    @Test
    void reviewedPublicationRejectsMissingCandidate() {
        assertThrows(jakarta.ws.rs.NotFoundException.class,
                () -> service.publish(5L, 7L, 0, "fingerprint", true));
        verify(versions).lockPublicationGate();
        verify(versions).findForUpdate(7L);
        verifyNoInteractions(sets, publicationImpact, assignmentValidator);
    }

    @Test
    void unreviewedPublicationIsRejected() {
        assertThrows(BadRequestException.class, () -> service.publish(5L, 7L, 0));
        verify(versions, never()).flush();
    }

    @Test
    void validatesCreateAndUpdateBeforeAccessingPersistence() {
        assertThrows(BadRequestException.class, () -> service.createConfigurationSet(null, null, ConfigSetScopeType.GLOBAL, "name"));
        assertThrows(BadRequestException.class, () -> service.createConfigurationSet(0L, null, ConfigSetScopeType.GLOBAL, "name"));
        assertThrows(BadRequestException.class, () -> service.createConfigurationSet(1L, null, null, "name"));
        assertThrows(BadRequestException.class, () -> service.createConfigurationSet(1L, null, ConfigSetScopeType.SITE, "name"));
        assertThrows(BadRequestException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.GLOBAL, "name"));
        assertThrows(BadRequestException.class, () -> service.createConfigurationSet(1L, null, ConfigSetScopeType.ORGANIZATION, "name"));
        assertThrows(BadRequestException.class, () -> service.createConfigurationSet(1L, 0L, ConfigSetScopeType.ORGANIZATION, "name"));
        assertThrows(BadRequestException.class, () -> service.createConfigurationSet(1L, null, ConfigSetScopeType.GLOBAL, " "));
        assertThrows(BadRequestException.class, () -> service.updateConfigurationSet(0L, "name", 0L));
        assertThrows(BadRequestException.class, () -> service.updateConfigurationSet(1L, null, 0L));
        assertThrows(BadRequestException.class, () -> service.updateConfigurationSet(1L, "name", null));
        assertThrows(BadRequestException.class, () -> service.updateConfigurationSet(1L, "name", -1L));
        verifyNoInteractions(deviceTypes, sets);
    }

    @Test
    void anonymousMissingAndInactiveUsersAreForbiddenEvenForAdmin() {
        when(identity.isAnonymous()).thenReturn(true, false, false);
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, null, ConfigSetScopeType.GLOBAL, "name"));
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, null, ConfigSetScopeType.GLOBAL, "name"));
        User user = new User();
        when(identity.getRealUser()).thenReturn(user);
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, null, ConfigSetScopeType.GLOBAL, "name"));
        verifyNoInteractions(deviceTypes, sets);
    }

    @Test
    void supervisorWithMatchingOrganizationCanUpdate() {
        User user = activeUser();
        user.setOrganization(organization(2, "org"));
        user.setRoles(Set.of("supervisor"));
        ConfigurationSet set = organizationSet();
        when(sets.findForUpdate(5L)).thenReturn(Optional.of(set));
        var result = service.updateConfigurationSet(5L, "new", 0L);
        assertEquals(5L, result.id());
        assertEquals("new", result.displayName());
        assertEquals(0L, result.recordVersion());
        verify(sets).flush();
    }

    @Test
    void userWithoutSupervisorRoleCannotUpdate() {
        User user = activeUser();
        user.setOrganization(organization(2, "org"));
        when(sets.findForUpdate(5L)).thenReturn(Optional.of(organizationSet()));
        assertThrows(ForbiddenException.class, () -> service.updateConfigurationSet(5L, "new", 0L));
        verify(sets, never()).flush();
    }

    @Test
    void deniesMissingOrganizationAndWrongTarget() {
        User user = activeUser();
        user.setRoles(Set.of("SUPERVISOR"));
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.ORGANIZATION, "name"));
        user.setOrganization(organization(2, "org"));
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, 3L, ConfigSetScopeType.ORGANIZATION, "name"));
        verifyNoInteractions(deviceTypes, sets);
    }

    @Test
    void deniesGlobalSupervisor() {
        User user = activeUser();
        user.setOrganization(organization(2, "org"));
        user.setRoles(Set.of("SUPERVISOR"));
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, null, ConfigSetScopeType.GLOBAL, "name"));
        verifyNoInteractions(deviceTypes, sets);
    }

    @Test
    void adminCreatesSetAndFlushes() {
        admin();
        DeviceType device = new DeviceType();
        when(deviceTypes.findForUpdate(1L)).thenReturn(Optional.of(device));
        doAnswer(invocation -> {
            ((ConfigurationSet) invocation.getArgument(0)).setId(7L);
            return null;
        }).when(sets).save(any());
        var result = service.createConfigurationSet(1L, null, ConfigSetScopeType.GLOBAL, "name");
        assertEquals(7L, result.id());
        assertEquals("name", result.displayName());
        ArgumentCaptor<ConfigurationSet> captor = ArgumentCaptor.forClass(ConfigurationSet.class);
        verify(sets).save(captor.capture());
        assertSame(device, captor.getValue().getDeviceType());
        assertEquals(ConfigSetScopeType.GLOBAL, captor.getValue().getScopeType());
        assertNull(captor.getValue().getOrganization());
        verify(sets).exists(1L, null, ConfigSetScopeType.GLOBAL);
        var order = org.mockito.Mockito.inOrder(deviceTypes, sets);
        order.verify(deviceTypes).findForUpdate(1L);
        order.verify(sets).exists(1L, null, ConfigSetScopeType.GLOBAL);
        order.verify(sets).save(any());
        verify(sets).flush();
    }

    @Test
    void missingReferencesAndDuplicateAreRejected() {
        admin();
        assertThrows(NotFoundException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.ORGANIZATION, "name"));
        when(deviceTypes.findForUpdate(1L)).thenReturn(Optional.of(new DeviceType()));
        assertThrows(NotFoundException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.ORGANIZATION, "name"));
        when(organizations.find(2L)).thenReturn(Optional.of(organization(2, "org")));
        when(sets.exists(1L, 2L, ConfigSetScopeType.ORGANIZATION)).thenReturn(true);
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.ORGANIZATION, "name")).getResponse().getStatus());
        verify(sets, never()).save(any());
    }

    @Test
    void updateHandlesMissingStaleAndOptimisticConflict() {
        when(sets.findForUpdate(5L)).thenReturn(Optional.empty(), Optional.of(organizationSet()));
        assertThrows(NotFoundException.class, () -> service.updateConfigurationSet(5L, "new", 0L));
        admin();
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.updateConfigurationSet(5L, "new", 1L)).getResponse().getStatus());
        verify(sets, never()).flush();
        doThrow(new OptimisticLockException()).when(sets).flush();
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.updateConfigurationSet(5L, "new", 0L)).getResponse().getStatus());
    }

    @Test
    void draftValidatesAndRejectsMissingForbiddenAndForeignSource() {
        assertThrows(BadRequestException.class, () -> service.createDraft(null, null));
        assertThrows(BadRequestException.class, () -> service.createDraft(1L, 0L));
        assertThrows(NotFoundException.class, () -> service.createDraft(5L, null));
        ConfigurationSet set = organizationSet();
        when(sets.findForUpdate(5L)).thenReturn(Optional.of(set));
        assertThrows(ForbiddenException.class, () -> service.createDraft(5L, 7L));
        verify(versions, org.mockito.Mockito.times(2)).lockPublicationGate();
        verify(versions, never()).findForUpdate(any());
        admin();
        when(versions.findForUpdate(7L)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.createDraft(5L, 7L));
        ConfigurationVersion source = new ConfigurationVersion();
        ConfigurationSet other = new ConfigurationSet();
        other.setId(6L);
        source.setConfigurationSet(other);
        when(versions.findForUpdate(7L)).thenReturn(Optional.of(source));
        assertThrows(BadRequestException.class, () -> service.createDraft(5L, 7L));
        verify(versions, never()).save(any());
    }

    @Test
    void draftCopiesSectionsAndLinksWithoutChangingSource() {
        admin();
        ConfigurationSet set = organizationSet();
        when(sets.findForUpdate(5L)).thenReturn(Optional.of(set));
        ConfigurationVersion source = new ConfigurationVersion();
        source.setConfigurationSet(set);
        source.setIntakePhotoRequired(true);
        source.setFinalPhotoRequired(false);
        source.setFamilyOnlyStart(false);
        source.setTypeUsesFamily(false);
        source.setMetadata(java.util.Map.of("unrelated", "value", "statusInstructions", java.util.Map.of("ON_HOLD", "old")));
        ConfigurationSection section = new ConfigurationSection();
        section.setSectionDefinition(new ConfigSectionDefinition());
        section.setRequired(true);
        section.setSortOrder(8);
        section.setScoreLowerCutoff(new java.math.BigDecimal("3"));
        section.setScoreUpperCutoff(new java.math.BigDecimal("7"));
        section.setScrapOnAllScoredRulesFail(false);
        Rule rule = new Rule();
        rule.setId(11L);
        rule.setHandlingInstructions("Copied guidance");
        ConfigSectionRule original = new ConfigSectionRule();
        original.setRule(rule);
        original.setSortOrder(4);
        section.setRules(List.of(original));
        source.setConfigurationSections(List.of(section));
        when(versions.findForUpdate(7L)).thenReturn(Optional.of(source));
        when(versions.nextVersionNumber(5L)).thenReturn(3);
        doAnswer(invocation -> { ((ConfigurationVersion) invocation.getArgument(0)).setId(9L); return null; })
                .when(versions).save(any());
        doAnswer(invocation -> {
            ConfigurationSection copy = invocation.getArgument(0);
            copy.setId(10L);
            return copy;
        }).when(sections).save(any());
        var result = service.createDraft(5L, 7L, java.util.Map.of("ON_HOLD", "new"));
        var order = org.mockito.Mockito.inOrder(sets, versions);
        order.verify(versions).lockPublicationGate();
        order.verify(sets).findForUpdate(5L);
        order.verify(versions).findForUpdate(7L);
        order.verify(versions).nextVersionNumber(5L);
        assertEquals(9L, result.id());
        assertEquals(3, result.versionNumber());
        ArgumentCaptor<ConfigurationVersion> draft = ArgumentCaptor.forClass(ConfigurationVersion.class);
        verify(versions).save(draft.capture());
        assertEquals(ConfigVersionStateType.DRAFT, draft.getValue().getStatus());
        assertEquals(true, draft.getValue().getIntakePhotoRequired());
        assertEquals(false, draft.getValue().getFinalPhotoRequired());
        assertEquals(false, draft.getValue().getFamilyOnlyStart());
        assertEquals(false, draft.getValue().getTypeUsesFamily());
        assertEquals("value", draft.getValue().getMetadata().get("unrelated"));
        assertEquals(java.util.Map.of("ON_HOLD", "new"), draft.getValue().getMetadata().get("statusInstructions"));
        assertEquals(java.util.Map.of("ON_HOLD", "old"), source.getMetadata().get("statusInstructions"));
        ArgumentCaptor<ConfigurationSection> sectionCopy = ArgumentCaptor.forClass(ConfigurationSection.class);
        ArgumentCaptor<ConfigSectionRule> linkCopy = ArgumentCaptor.forClass(ConfigSectionRule.class);
        verify(sections).save(sectionCopy.capture());
        verify(links).save(linkCopy.capture());
        ConfigurationSection copy = sectionCopy.getValue();
        ConfigSectionRule link = linkCopy.getValue();
        assertSame(draft.getValue(), copy.getConfigurationVersion());
        assertEquals(8, copy.getSortOrder());
        assertEquals(true, copy.getRequired());
        assertEquals(new java.math.BigDecimal("3"), copy.getScoreLowerCutoff());
        assertEquals(new java.math.BigDecimal("7"), copy.getScoreUpperCutoff());
        assertEquals(false, copy.getScrapOnAllScoredRulesFail());
        assertSame(rule, link.getRule());
        assertEquals("Copied guidance", link.getRule().getHandlingInstructions());
        assertSame(copy, link.getConfigurationSection());
        assertEquals(4, link.getSortOrder());
        assertEquals(10L, link.getId().configurationSectionId());
        assertSame(original, section.getRules().getFirst());
        verify(versions).flush();
    }

    @Test
    void draftRejectsInvalidInstructionKeysAndNullValues() {
        assertThrows(BadRequestException.class, () -> service.createDraft(5L, null, java.util.Map.of("FAILED", "x")));
        var invalid = new java.util.HashMap<String, String>();
        invalid.put("ON_HOLD", null);
        assertThrows(BadRequestException.class, () -> service.createDraft(5L, null, invalid));
        invalid.clear();
        invalid.put(null, "invalid");
        assertThrows(BadRequestException.class, () -> service.createDraft(5L, null, invalid));
        verify(versions, never()).save(any());
    }

    private SectionWriteRequest sectionRequest(List<Long> ids, Integer token) {
        return new SectionWriteRequest("a", OverrideModeType.MERGE, true, 0, ids, token);
    }

    private RuleWriteRequest ruleRequest(RuleType type, Integer token) {
        return new RuleWriteRequest(
                "key",
                type,
                "Name",
                null,
                null,
                token,
                type == RuleType.SAFETY_GATE ? nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.HazardousAnswer.NO : null,
                null);
    }

    @Test
    void supervisorCannotEditGloballyOwnedLinkedRule() {
        var draft = sectionDraft();
        User user = activeUser();
        user.setRoles(Set.of("SUPERVISOR"));
        user.setOrganization(draft.getConfigurationSet().getOrganization());
        Rule original = new Rule();
        when(ruleDao.find(1L)).thenReturn(Optional.of(original));
        when(ruleDao.findLinksInVersion(7L, 1L)).thenReturn(List.of(new ConfigSectionRule()));
        assertThrows(ForbiddenException.class, () -> service.updateRule(7L, 1L, ruleRequest(RuleType.SAFETY_GATE, 0)));
        verify(ruleDao, never()).save(any());
    }

    @Test
    void supervisorCanReferenceGlobalRuleInOwnedDraft() {
        var draft = sectionDraft();
        User user = activeUser();
        user.setRoles(Set.of("SUPERVISOR"));
        user.setOrganization(draft.getConfigurationSet().getOrganization());
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setSectionKey("a");
        definition.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.SAFETY_CHECK);
        when(definitions.find("a")).thenReturn(Optional.of(definition));
        Rule rule = new Rule();
        rule.setId(1L);
        rule.setRuleType(RuleType.SAFETY_GATE);
        when(ruleDao.find(1L)).thenReturn(Optional.of(rule));
        doAnswer(invocation -> { ((ConfigurationSection) invocation.getArgument(0)).setId(3L); return invocation.getArgument(0); })
                .when(sections).save(any());
        service.createSection(7L, sectionRequest(List.of(1L), null));
        verify(versions).incrementRevision(draft);
        ArgumentCaptor<ConfigSectionRule> saved = ArgumentCaptor.forClass(ConfigSectionRule.class);
        verify(links).save(saved.capture());
        assertSame(rule, saved.getValue().getRule());
    }

    @Test
    void sectionAcceptsRuleOfDifferentTypeThanItsPhase() {
        admin();
        sectionDraft();
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setSectionKey("a");
        definition.setPhaseType(WorkflowPhaseType.SAFETY_CHECK);
        when(definitions.find("a")).thenReturn(Optional.of(definition));
        Rule rule = new Rule();
        rule.setId(1L);
        rule.setRuleType(RuleType.INSPECTION_POINT);
        when(ruleDao.find(1L)).thenReturn(Optional.of(rule));
        doAnswer(invocation -> { ((ConfigurationSection) invocation.getArgument(0)).setId(3L); return invocation.getArgument(0); })
                .when(sections).save(any());
        service.createSection(7L, sectionRequest(List.of(1L), null));
        verify(links).save(any());
    }

    @Test
    void createsWeightedSectionWithExplicitZeroAndFalse() {
        admin();
        sectionDraft();
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setSectionKey("a");
        definition.setPhaseType(WorkflowPhaseType.INSPECTION);
        when(definitions.find("a")).thenReturn(Optional.of(definition));
        Rule first = new Rule();
        first.setId(1L);
        first.setRuleType(RuleType.INSPECTION_POINT);
        Rule second = new Rule();
        second.setId(2L);
        second.setRuleType(RuleType.SAFETY_GATE);
        when(ruleDao.find(1L)).thenReturn(Optional.of(first));
        when(ruleDao.find(2L)).thenReturn(Optional.of(second));
        doAnswer(invocation -> { ((ConfigurationSection) invocation.getArgument(0)).setId(3L); return null; })
                .when(sections).save(any());
        var request = new SectionWriteRequest("a", OverrideModeType.MERGE, true, 0, null, null,
                BigDecimal.ZERO, BigDecimal.TEN, false,
                List.of(new SectionRuleWrite(1L, BigDecimal.ZERO), new SectionRuleWrite(2L, BigDecimal.TEN)));
        service.createSection(7L, request);
        var section = ArgumentCaptor.forClass(ConfigurationSection.class);
        verify(sections).save(section.capture());
        assertEquals(BigDecimal.ZERO, section.getValue().getScoreLowerCutoff());
        assertEquals(false, section.getValue().getScrapOnAllScoredRulesFail());
        var savedLinks = ArgumentCaptor.forClass(ConfigSectionRule.class);
        verify(links, org.mockito.Mockito.times(2)).save(savedLinks.capture());
        assertEquals(BigDecimal.ZERO, savedLinks.getAllValues().get(0).getScoreWeight());
        assertEquals(BigDecimal.TEN, savedLinks.getAllValues().get(1).getScoreWeight());
        assertEquals(1, savedLinks.getAllValues().get(1).getSortOrder());
    }

    @Test
    void updateCanRetainOrClearCutoffsAndRejectsConflictingValues() {
        admin();
        var draft = sectionDraft();
        var definition = new ConfigSectionDefinition();
        definition.setSectionKey("a");
        definition.setPhaseType(WorkflowPhaseType.INSPECTION);
        var section = new ConfigurationSection();
        section.setConfigurationVersion(draft);
        section.setSectionDefinition(definition);
        section.setScoreLowerCutoff(BigDecimal.ONE);
        section.setScoreUpperCutoff(BigDecimal.TEN);
        when(definitions.find("a")).thenReturn(Optional.of(definition));
        when(sections.find(1L)).thenReturn(Optional.of(section));
        when(sections.incrementVersion(section, 0)).thenReturn(true);
        service.updateSection(7L, 1L, sectionRequest(List.of(), 0));
        assertEquals(BigDecimal.ONE, section.getScoreLowerCutoff());
        assertEquals(BigDecimal.TEN, section.getScoreUpperCutoff());
        var clear = new SectionWriteRequest("a", OverrideModeType.MERGE, true, 0, List.of(), 0,
                null, null, null, null, true);
        service.updateSection(7L, 1L, clear);
        assertNull(section.getScoreLowerCutoff());
        assertNull(section.getScoreUpperCutoff());
        var conflict = new SectionWriteRequest("a", OverrideModeType.MERGE, true, 0, List.of(), 0,
                BigDecimal.ONE, BigDecimal.TEN, null, null, true);
        assertThrows(BadRequestException.class, () -> service.updateSection(7L, 1L, conflict));
        verify(versions, org.mockito.Mockito.times(2)).incrementRevision(draft);
    }

    @Test
    void supervisorCanCopyEditOwnRuleWithGlobalApplicability() {
        var draft = sectionDraft();
        User user = activeUser();
        user.setRoles(Set.of("SUPERVISOR"));
        user.setOrganization(draft.getConfigurationSet().getOrganization());
        Rule original = new Rule();
        original.setRuleKey("key");
        original.setOrganization(draft.getConfigurationSet().getOrganization());
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.SAFETY_CHECK);
        ConfigurationSection section = new ConfigurationSection();
        section.setId(3L);
        section.setSectionDefinition(definition);
        ConfigSectionRule link = new ConfigSectionRule();
        link.setConfigurationSection(section);
        link.setRule(original);
        when(ruleDao.find(1L)).thenReturn(Optional.of(original));
        when(ruleDao.findLinksInVersion(7L, 1L)).thenReturn(List.of(link));
        doAnswer(invocation -> { ((Rule) invocation.getArgument(0)).setId(2L); return null; }).when(ruleDao).save(any());
        when(sections.incrementVersion(section, 0)).thenReturn(true);
        assertEquals(2L, service.updateRule(7L, 1L, ruleRequest(RuleType.SAFETY_GATE, 0)).id());
        verify(versions).incrementRevision(draft);
        ArgumentCaptor<Rule> saved = ArgumentCaptor.forClass(Rule.class);
        verify(ruleDao).save(saved.capture());
        assertSame(original.getOrganization(), saved.getValue().getOrganization());
        verify(links).remove(link);
    }

    @Test
    void ruleCreateScopesToSet() {
        admin();
        var draft = sectionDraft();
        var result = service.createRule(7L, ruleRequest(RuleType.SAFETY_GATE, null));
        ArgumentCaptor<Rule> saved = ArgumentCaptor.forClass(Rule.class);
        verify(ruleDao).save(saved.capture());
        assertSame(draft.getConfigurationSet().getOrganization(), saved.getValue().getOrganization());
        assertEquals("key", saved.getValue().getRuleKey());
        assertEquals(0, result.recordVersion());
    }

    @Test
    void createsRuleWithHazardousAnswerAndPriority() {
        admin();
        sectionDraft();
        var request = new RuleWriteRequest("key", RuleType.SAFETY_GATE, "Name", null, null, null,
                nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.HazardousAnswer.NO,
                nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.EscalationPriority.URGENT);
        service.createRule(7L, request);
        var saved = ArgumentCaptor.forClass(Rule.class);
        verify(ruleDao).save(saved.capture());
        assertEquals(request.hazardousAnswer(), saved.getValue().getHazardousAnswer());
        assertEquals(request.safetyPriority(), saved.getValue().getSafetyPriority());
    }

    @Test
    void ruleCreatePersistsExecutionSettings() {
        admin();
        sectionDraft();
        var settings = new ConfigurationWriteService.RuleExecutionSettings(
                true, "repair", true);
        service.createRule(7L, ruleRequest(RuleType.INSPECTION_POINT, null), settings);
        ArgumentCaptor<Rule> saved = ArgumentCaptor.forClass(Rule.class);
        verify(ruleDao).save(saved.capture());
        assertEquals(true, saved.getValue().getFixable());
        assertEquals("repair", saved.getValue().getCorrectiveAction());
        assertEquals(true, saved.getValue().getPhotoRequired());
    }

    @Test
    void ruleUpdateReplacesAllLinksAndRejectsStaleRequests() {
        admin();
        sectionDraft();
        Rule original = new Rule();
        original.setId(1L);
        original.setRuleKey("key");
        original.setRuleType(RuleType.SAFETY_GATE);
        original.setFixable(false);
        original.setCorrectiveAction("repair");
        original.setPhotoRequired(true);
        original.setHazardousAnswer(nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.HazardousAnswer.YES);
        original.setSafetyPriority(nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.EscalationPriority.URGENT);
        var riskCharacteristic = new nl.saxion.e6.recondition.domain.entity.RiskCharacteristic();
        original.setRiskCharacteristic(riskCharacteristic);
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.SAFETY_CHECK);
        ConfigurationSection section = new ConfigurationSection();
        section.setId(3L);
        section.setSectionDefinition(definition);
        ConfigSectionRule link = new ConfigSectionRule();
        link.setRule(original);
        link.setConfigurationSection(section);
        link.setSortOrder(7);
        when(ruleDao.find(1L)).thenReturn(Optional.of(original));
        when(ruleDao.findLinksInVersion(7L, 1L)).thenReturn(List.of(link));
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.updateRule(7L, 1L, ruleRequest(RuleType.SAFETY_GATE, 1))).getResponse().getStatus());
        doAnswer(invocation -> { ((Rule) invocation.getArgument(0)).setId(2L); return null; }).when(ruleDao).save(any());
        when(sections.incrementVersion(section, 0)).thenReturn(true);
        var result = service.updateRule(7L, 1L, ruleRequest(RuleType.SAFETY_GATE, 0));
        assertEquals(2L, result.id());
        verify(links).remove(link);
        ArgumentCaptor<ConfigSectionRule> replacement = ArgumentCaptor.forClass(ConfigSectionRule.class);
        verify(links).save(replacement.capture());
        assertEquals(7, replacement.getValue().getSortOrder());
        assertEquals(2L, replacement.getValue().getRule().getId());
        assertEquals(RuleType.SAFETY_GATE, replacement.getValue().getRule().getRuleType());
        assertNull(replacement.getValue().getRule().getFixable());
        assertNull(replacement.getValue().getRule().getCorrectiveAction());
        assertEquals(false, replacement.getValue().getRule().getPhotoRequired());
        assertEquals(nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.HazardousAnswer.NO, replacement.getValue().getRule().getHazardousAnswer());
        assertEquals(original.getSafetyPriority(), replacement.getValue().getRule().getSafetyPriority());
        assertSame(riskCharacteristic, replacement.getValue().getRule().getRiskCharacteristic());
        assertTrue(replacement.getValue().getRule().isSafetyRelated());
        assertEquals("key", original.getRuleKey());
        verify(sections).incrementVersion(section, 0);
    }

    @Test
    void ruleUpdateUsesNewTypeDefaultsWhenSectionAllowsTypeChange() {
        admin();
        sectionDraft();
        Rule original = new Rule();
        original.setRuleKey("key");
        original.setRuleType(RuleType.INSPECTION_POINT);
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.INSPECTION);
        ConfigurationSection section = new ConfigurationSection();
        section.setId(3L);
        section.setSectionDefinition(definition);
        ConfigSectionRule link = new ConfigSectionRule();
        link.setRule(original);
        link.setConfigurationSection(section);
        when(ruleDao.find(1L)).thenReturn(Optional.of(original));
        when(ruleDao.findLinksInVersion(7L, 1L)).thenReturn(List.of(link));
        when(sections.incrementVersion(section, 0)).thenReturn(true);
        service.updateRule(7L, 1L, ruleRequest(RuleType.SAFETY_GATE, 0));
        ArgumentCaptor<Rule> saved = ArgumentCaptor.forClass(Rule.class);
        verify(ruleDao).save(saved.capture());
        assertEquals(RuleType.SAFETY_GATE, saved.getValue().getRuleType());
        assertEquals(RuleType.INSPECTION_POINT, original.getRuleType());
    }

    @Test
    void ruleUpdateOverridesSuppliedSettingsAndPreservesOmittedValues() {
        admin();
        sectionDraft();
        Rule original = new Rule();
        original.setRuleKey("key");
        original.setRuleType(RuleType.INSPECTION_POINT);
        original.setFixable(true);
        original.setCorrectiveAction("repair");
        original.setPhotoRequired(true);
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.INSPECTION);
        ConfigurationSection section = new ConfigurationSection();
        section.setId(3L);
        section.setSectionDefinition(definition);
        ConfigSectionRule link = new ConfigSectionRule();
        link.setRule(original);
        link.setConfigurationSection(section);
        when(ruleDao.find(1L)).thenReturn(Optional.of(original));
        when(ruleDao.findLinksInVersion(7L, 1L)).thenReturn(List.of(link));
        when(sections.incrementVersion(section, 0)).thenReturn(true);
        var settings = new ConfigurationWriteService.RuleExecutionSettings(true, "new action", false);
        service.updateRule(7L, 1L, ruleRequest(RuleType.INSPECTION_POINT, 0), settings);
        ArgumentCaptor<Rule> saved = ArgumentCaptor.forClass(Rule.class);
        verify(ruleDao).save(saved.capture());
        assertEquals(true, saved.getValue().getFixable());
        assertEquals("new action", saved.getValue().getCorrectiveAction());
        assertEquals(false, saved.getValue().getPhotoRequired());
        assertEquals(true, original.getFixable());
        assertEquals(true, original.getPhotoRequired());
    }

    private ConfigurationVersion sectionDraft() {
        ConfigurationVersion draft = new ConfigurationVersion();
        draft.setId(7L);
        draft.setConfigurationSet(organizationSet());
        draft.setStatus(ConfigVersionStateType.DRAFT);
        when(versions.findForUpdate(7L)).thenReturn(Optional.of(draft));
        return draft;
    }

    @Test
    void sectionRejectsInvalidInputBeforeLocking() {
        assertThrows(BadRequestException.class, () -> service.createSection(7L, sectionRequest(List.of(1L, 1L), null)));
        assertThrows(BadRequestException.class, () -> service.updateSection(7L, 1L, sectionRequest(List.of(), null)));
        assertThrows(BadRequestException.class, () -> service.createSection(7L, sectionRequest(List.of(0L), null)));
        verifyNoInteractions(versions);
    }

    @Test
    void rejectsInvalidScoringBeforeLocking() {
        var badWeight = new SectionWriteRequest("a", OverrideModeType.MERGE, false, 0, null, null,
                BigDecimal.ZERO, BigDecimal.TEN, false, List.of(new SectionRuleWrite(1L, BigDecimal.valueOf(11))));
        var badCutoffs = new SectionWriteRequest("a", OverrideModeType.MERGE, false, 0, List.of(), null,
                BigDecimal.TEN, BigDecimal.ZERO, false, null);
        assertThrows(BadRequestException.class, () -> service.createSection(7L, badWeight));
        assertThrows(BadRequestException.class, () -> service.createSection(7L, badCutoffs));
        verifyNoInteractions(versions);
    }

    @Test
    void sectionEnforcesAuthorizationDraftAndParent() {
        ConfigurationVersion draft = sectionDraft();
        assertThrows(ForbiddenException.class, () -> service.createSection(7L, sectionRequest(List.of(), null)));
        admin();
        draft.setStatus(ConfigVersionStateType.PUBLISHED);
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.createSection(7L, sectionRequest(List.of(), null))).getResponse().getStatus());
        draft.setStatus(ConfigVersionStateType.DRAFT);
        ConfigurationVersion other = new ConfigurationVersion();
        other.setId(8L);
        ConfigurationSection section = new ConfigurationSection();
        section.setConfigurationVersion(other);
        when(sections.find(1L)).thenReturn(Optional.of(section));
        assertThrows(NotFoundException.class, () -> service.updateSection(7L, 1L, sectionRequest(List.of(), 0)));
        verify(links, never()).save(any());
    }

    @Test
    void sectionRejectsForeignDefinitionAndAcceptsMixedRuleType() {
        admin();
        sectionDraft();
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setSectionKey("a");
        definition.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.SAFETY_CHECK);
        definition.setOrganization(organization(3, "other"));
        when(definitions.find("a")).thenReturn(Optional.of(definition));
        assertThrows(BadRequestException.class, () -> service.createSection(7L, sectionRequest(List.of(), null)));
        definition.setOrganization(null);
        Rule rule = new Rule();
        rule.setRuleType(RuleType.INSPECTION_POINT);
        when(ruleDao.find(1L)).thenReturn(Optional.of(rule));
        service.createSection(7L, sectionRequest(List.of(1L), null));
        verify(sections).save(any());
    }

    @Test
    void sectionRejectsMissingDuplicateForeignAndWrongFamilyReferences() {
        admin();
        ConfigurationVersion draft = sectionDraft();
        assertThrows(NotFoundException.class, () -> service.createSection(7L, sectionRequest(List.of(), null)));
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setSectionKey("a");
        definition.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.SAFETY_CHECK);
        when(definitions.find("a")).thenReturn(Optional.of(definition));
        when(sections.definitionExists(7L, "a", null)).thenReturn(true, false);
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.createSection(7L, sectionRequest(List.of(), null))).getResponse().getStatus());
        assertThrows(NotFoundException.class, () -> service.createSection(7L, sectionRequest(List.of(1L), null)));
        Rule rule = new Rule();
        rule.setRuleType(RuleType.SAFETY_GATE);
        rule.setOrganization(organization(3, "other"));
        when(ruleDao.find(1L)).thenReturn(Optional.of(rule));
        assertThrows(BadRequestException.class, () -> service.createSection(7L, sectionRequest(List.of(1L), null)));
        rule.setOrganization(null);
        DeviceFamily family = new DeviceFamily();
        family.setId(1L);
        DeviceFamily other = new DeviceFamily();
        other.setId(2L);
        DeviceType device = new DeviceType();
        device.setDeviceFamily(family);
        draft.getConfigurationSet().setDeviceType(device);
        rule.setDeviceFamily(other);
        assertThrows(BadRequestException.class, () -> service.createSection(7L, sectionRequest(List.of(1L), null)));
        verify(sections, never()).save(any());
    }

    @Test
    void createsEmptyDraftAndRejectsNumberOverflow() {
        admin();
        when(sets.findForUpdate(5L)).thenReturn(Optional.of(organizationSet()));
        when(versions.nextVersionNumber(5L)).thenReturn(1).thenThrow(new ArithmeticException());
        assertEquals(1, service.createDraft(5L, null).versionNumber());
        var savedDraft = org.mockito.ArgumentCaptor.forClass(ConfigurationVersion.class);
        verify(versions).save(savedDraft.capture());
        assertEquals("1.0.0", savedDraft.getValue().getSchemaVersion());
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.createDraft(5L, null)).getResponse().getStatus());
        verify(sections, never()).save(any());
        verify(links, never()).save(any());
    }

    @Test
    void unavailablePublicationRejectsInvalidRequestsWithoutAccessingCollaborators() {
        assertThrows(BadRequestException.class, () -> service.publish(null, 7L, 0, "fingerprint", true));
        assertThrows(BadRequestException.class, () -> service.publish(0L, 7L, 0, "fingerprint", true));
        assertThrows(BadRequestException.class, () -> service.publish(5L, null, 0, "fingerprint", true));
        assertThrows(BadRequestException.class, () -> service.publish(5L, 0L, 0, "fingerprint", true));
        assertThrows(BadRequestException.class, () -> service.publish(5L, 7L, -1, "fingerprint", true));
        assertThrows(BadRequestException.class, () -> service.publish(5L, 7L, 0, null, true));
        assertThrows(BadRequestException.class, () -> service.publish(5L, 7L, 0, " ", true));
        verifyNoInteractions(identity, versions, sets, publicationImpact, assignmentValidator);
    }

    @Test
    void publicationRejectsMissingCandidateRegardlessOfConfirmationOrRevision() {
        assertThrows(jakarta.ws.rs.NotFoundException.class,
                () -> service.publish(5L, 7L, 0, "fingerprint", false));
        assertThrows(jakarta.ws.rs.NotFoundException.class,
                () -> service.publish(5L, 7L, 1, "stale", true));
        verify(versions, org.mockito.Mockito.times(2)).lockPublicationGate();
        verify(versions, never()).flush();
        verifyNoInteractions(identity, sets, publicationImpact, assignmentValidator);
    }

    @Test
    void publishedHistoryPreventsRenamingSourceSet() {
        admin();
        when(sets.findForUpdate(5L)).thenReturn(Optional.of(organizationSet()));
        when(versions.hasPublishedHistory(5L)).thenReturn(true);
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.updateConfigurationSet(5L, "new", 0L)).getResponse().getStatus());
    }

    @Test
    void ruleCreateRejectsSafetyGateMissingHazardousAnswer() {
        var request = new RuleWriteRequest("key", RuleType.SAFETY_GATE, "Name", null, null, null,
                null, null, null, null);
        assertThrows(BadRequestException.class, () -> service.createRule(7L, request));
    }

    @Test
    void ruleCreateRejectsSafetyGateWithFixableOrCorrectiveAction() {
        var request = ruleRequest(RuleType.SAFETY_GATE, null);
        var withFixable = new ConfigurationWriteService.RuleExecutionSettings(true, null, null);
        var withAction = new ConfigurationWriteService.RuleExecutionSettings(null, "action", null);
        assertThrows(BadRequestException.class, () -> service.createRule(7L, request, withFixable));
        assertThrows(BadRequestException.class, () -> service.createRule(7L, request, withAction));
    }

    @Test
    void ruleCreateRejectsSafetyGateWithPhotoRequired() {
        var request = ruleRequest(RuleType.SAFETY_GATE, null);
        var withPhoto = new ConfigurationWriteService.RuleExecutionSettings(null, null, true);
        assertThrows(BadRequestException.class, () -> service.createRule(7L, request, withPhoto));
    }

    @Test
    void ruleCreateRejectsInspectionPointWithHazardousAnswerOrSafetyPriority() {
        var withHazard = new RuleWriteRequest("key", RuleType.INSPECTION_POINT, "Name", null, null, null,
                nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.HazardousAnswer.NO, null);
        var withPriority = new RuleWriteRequest("key", RuleType.INSPECTION_POINT, "Name", null, null, null,
                null, nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.EscalationPriority.NORMAL);
        var withScrap = new RuleWriteRequest("key", RuleType.INSPECTION_POINT, "Name", null, null, null,
                null, null, true, null);
        assertThrows(BadRequestException.class, () -> service.createRule(7L, withHazard));
        assertThrows(BadRequestException.class, () -> service.createRule(7L, withPriority));
        assertThrows(BadRequestException.class, () -> service.createRule(7L, withScrap));
    }

    @Test
    void ruleCreateRejectsInspectionPointWithCorrectiveActionWhenNotFixable() {
        var request = ruleRequest(RuleType.INSPECTION_POINT, null);
        var actionOnly = new ConfigurationWriteService.RuleExecutionSettings(null, "action", null);
        var fixableFalseWithAction = new ConfigurationWriteService.RuleExecutionSettings(false, "action", null);
        var blankAction = new ConfigurationWriteService.RuleExecutionSettings(true, "  ", null);
        assertThrows(BadRequestException.class, () -> service.createRule(7L, request, actionOnly));
        assertThrows(BadRequestException.class, () -> service.createRule(7L, request, fixableFalseWithAction));
        assertThrows(BadRequestException.class, () -> service.createRule(7L, request, blankAction));
    }

    @Test
    void ruleCreateRejectsApprovedActionWithSafetyOrDefectSettings() {
        var withHazard = new RuleWriteRequest("key", RuleType.APPROVED_ACTION, "Name", null, null, null,
                nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.HazardousAnswer.NO, null);
        var withFixable = new ConfigurationWriteService.RuleExecutionSettings(true, null, null);
        var withPhoto = new ConfigurationWriteService.RuleExecutionSettings(null, null, true);
        assertThrows(BadRequestException.class, () -> service.createRule(7L, withHazard));
        assertThrows(BadRequestException.class, () -> service.createRule(7L, ruleRequest(RuleType.APPROVED_ACTION, null), withFixable));
        assertThrows(BadRequestException.class, () -> service.createRule(7L, ruleRequest(RuleType.APPROVED_ACTION, null), withPhoto));
    }

    @Test
    void ruleCreateAssignsRiskCharacteristicToSafetyGateAndRejectsNonSafety() {
        admin();
        sectionDraft();
        var rc = new RiskCharacteristic();
        rc.setId(50L);
        when(riskCharacteristics.find(50L)).thenReturn(Optional.of(rc));

        var safetyRequest = new RuleWriteRequest("key", RuleType.SAFETY_GATE, "Name", null, null, null,
                nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.HazardousAnswer.NO, null, false, null, 50L, null);
        service.createRule(7L, safetyRequest);
        ArgumentCaptor<Rule> saved = ArgumentCaptor.forClass(Rule.class);
        verify(ruleDao).save(saved.capture());
        assertSame(rc, saved.getValue().getRiskCharacteristic());
        assertTrue(saved.getValue().isSafetyRelated());

        var inspectionRequest = new RuleWriteRequest("insp", RuleType.INSPECTION_POINT, "Insp", null, null, null,
                null, null, false, null, 50L, null);
        assertThrows(BadRequestException.class, () -> service.createRule(7L, inspectionRequest));

        var badIdRequest = new RuleWriteRequest("key2", RuleType.SAFETY_GATE, "Name", null, null, null,
                nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.HazardousAnswer.NO, null, false, null, -1L, null);
        assertThrows(BadRequestException.class, () -> service.createRule(7L, badIdRequest));
    }

    @Test
    void ruleUpdateCanResetRiskCharacteristic() {
        admin();
        sectionDraft();
        Rule original = new Rule();
        original.setRuleKey("key");
        original.setRuleType(RuleType.SAFETY_GATE);
        original.setHazardousAnswer(nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.HazardousAnswer.YES);
        var rc = new RiskCharacteristic();
        rc.setId(50L);
        original.setRiskCharacteristic(rc);

        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setPhaseType(WorkflowPhaseType.SAFETY_CHECK);
        ConfigurationSection section = new ConfigurationSection();
        section.setId(3L);
        section.setSectionDefinition(definition);
        ConfigSectionRule link = new ConfigSectionRule();
        link.setRule(original);
        link.setConfigurationSection(section);
        when(ruleDao.find(1L)).thenReturn(Optional.of(original));
        when(ruleDao.findLinksInVersion(7L, 1L)).thenReturn(List.of(link));
        when(sections.incrementVersion(section, 0)).thenReturn(true);

        var resetRequest = new RuleWriteRequest("key", RuleType.SAFETY_GATE, "Name", null, null, 0,
                nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.HazardousAnswer.YES, null, false, null, null, true);
        service.updateRule(7L, 1L, resetRequest);
        ArgumentCaptor<Rule> saved = ArgumentCaptor.forClass(Rule.class);
        verify(ruleDao).save(saved.capture());
        assertNull(saved.getValue().getRiskCharacteristic());
    }

    @Test
    void deleteDraftValidatesIds() {
        assertThrows(BadRequestException.class, () -> service.deleteDraft(null));
        assertThrows(BadRequestException.class, () -> service.deleteDraft(0L));
        assertThrows(BadRequestException.class, () -> service.deleteDraft(-1L));
        assertThrows(BadRequestException.class, () -> service.deleteDraft(1L, null));
        assertThrows(BadRequestException.class, () -> service.deleteDraft(0L, 1L));
    }

    @Test
    void deleteDraftRejectsNonDraftOrSite() {
        admin();
        ConfigurationSet set = new ConfigurationSet();
        set.setId(10L);
        set.setScopeType(ConfigSetScopeType.GLOBAL);
        ConfigurationVersion published = new ConfigurationVersion();
        published.setId(20L);
        published.setConfigurationSet(set);
        published.setStatus(ConfigVersionStateType.PUBLISHED);
        when(versions.findForUpdate(20L)).thenReturn(Optional.of(published));

        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.deleteDraft(20L)).getResponse().getStatus());
    }

    @Test
    void deleteDraftRejectsMismatchedSetId() {
        admin();
        ConfigurationSet set = new ConfigurationSet();
        set.setId(10L);
        set.setScopeType(ConfigSetScopeType.GLOBAL);
        ConfigurationVersion draft = new ConfigurationVersion();
        draft.setId(20L);
        draft.setConfigurationSet(set);
        draft.setStatus(ConfigVersionStateType.DRAFT);
        when(versions.findForUpdate(20L)).thenReturn(Optional.of(draft));

        assertThrows(BadRequestException.class, () -> service.deleteDraft(99L, 20L));
    }

    @Test
    void deleteDraftRemovesSectionsLinksAndVersion() {
        admin();
        ConfigurationSet set = new ConfigurationSet();
        set.setId(10L);
        set.setScopeType(ConfigSetScopeType.GLOBAL);
        ConfigurationVersion draft = new ConfigurationVersion();
        draft.setId(20L);
        draft.setConfigurationSet(set);
        draft.setStatus(ConfigVersionStateType.DRAFT);
        when(versions.findForUpdate(20L)).thenReturn(Optional.of(draft));

        ConfigurationSection section = new ConfigurationSection();
        section.setId(30L);
        ConfigSectionRule link = new ConfigSectionRule();
        when(sections.findByVersion(20L)).thenReturn(List.of(section));
        when(links.findBySection(30L)).thenReturn(List.of(link));

        service.deleteDraft(10L, 20L);

        verify(links).remove(link);
        verify(sections).remove(section);
        verify(versions).deleteDraftDependencies(20L);
        verify(versions).remove(draft);
        verify(versions).flush();
        verify(sets).remove(set);
        verify(sets).flush();
    }

    @Test
    void deleteDraftRetainsSetWhenOtherVersionsExist() {
        admin();
        ConfigurationSet set = new ConfigurationSet();
        set.setId(10L);
        set.setScopeType(ConfigSetScopeType.GLOBAL);
        ConfigurationVersion draft = new ConfigurationVersion();
        draft.setId(20L);
        draft.setConfigurationSet(set);
        draft.setStatus(ConfigVersionStateType.DRAFT);
        when(versions.findForUpdate(20L)).thenReturn(Optional.of(draft));
        when(versions.countBySet(10L)).thenReturn(1L);

        service.deleteDraft(10L, 20L);

        verify(versions).remove(draft);
        verify(sets, never()).remove(any());
    }

    @Test
    void cleanupEmptySetsDelegatesToDao() {
        when(sets.cleanupEmptySets()).thenReturn(3);
        assertEquals(3, service.cleanupEmptySets());
        verify(sets).cleanupEmptySets();
    }

    @Test
    void deleteSectionValidatesIds() {
        assertThrows(BadRequestException.class, () -> service.deleteSection(null, 1L));
        assertThrows(BadRequestException.class, () -> service.deleteSection(0L, 1L));
        assertThrows(BadRequestException.class, () -> service.deleteSection(-1L, 1L));
        assertThrows(BadRequestException.class, () -> service.deleteSection(1L, null));
        assertThrows(BadRequestException.class, () -> service.deleteSection(1L, 0L));
        assertThrows(BadRequestException.class, () -> service.deleteSection(1L, -1L));
    }

    @Test
    void deleteSectionRejectsNonDraft() {
        admin();
        ConfigurationSet set = new ConfigurationSet();
        set.setId(10L);
        set.setScopeType(ConfigSetScopeType.GLOBAL);
        ConfigurationVersion published = new ConfigurationVersion();
        published.setId(20L);
        published.setConfigurationSet(set);
        published.setStatus(ConfigVersionStateType.PUBLISHED);
        when(versions.findForUpdate(20L)).thenReturn(Optional.of(published));

        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.deleteSection(20L, 1L)).getResponse().getStatus());
    }

    @Test
    void deleteSectionRejectsNotFoundOrMismatchedVersion() {
        admin();
        ConfigurationSet set = new ConfigurationSet();
        set.setId(10L);
        set.setScopeType(ConfigSetScopeType.GLOBAL);
        ConfigurationVersion draft = new ConfigurationVersion();
        draft.setId(20L);
        draft.setConfigurationSet(set);
        draft.setStatus(ConfigVersionStateType.DRAFT);
        when(versions.findForUpdate(20L)).thenReturn(Optional.of(draft));

        when(sections.find(30L)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.deleteSection(20L, 30L));

        ConfigurationVersion otherDraft = new ConfigurationVersion();
        otherDraft.setId(99L);
        ConfigurationSection section = new ConfigurationSection();
        section.setId(30L);
        section.setConfigurationVersion(otherDraft);
        when(sections.find(30L)).thenReturn(Optional.of(section));
        assertThrows(NotFoundException.class, () -> service.deleteSection(20L, 30L));
    }

    @Test
    void deleteSectionRemovesLinksSectionAndIncrementsRevision() {
        admin();
        ConfigurationSet set = new ConfigurationSet();
        set.setId(10L);
        set.setScopeType(ConfigSetScopeType.GLOBAL);
        ConfigurationVersion draft = new ConfigurationVersion();
        draft.setId(20L);
        draft.setConfigurationSet(set);
        draft.setStatus(ConfigVersionStateType.DRAFT);
        when(versions.findForUpdate(20L)).thenReturn(Optional.of(draft));

        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        ConfigurationSection section = new ConfigurationSection();
        section.setId(30L);
        section.setConfigurationVersion(draft);
        section.setSectionDefinition(definition);
        when(sections.find(30L)).thenReturn(Optional.of(section));

        ConfigSectionRule link = new ConfigSectionRule();
        when(links.findBySection(30L)).thenReturn(List.of(link));

        service.deleteSection(20L, 30L);

        verify(links).remove(link);
        verify(sections).remove(section);
        verify(sections).flush();
        verify(versions).incrementRevision(draft);
    }

    @Test
    void deleteRuleValidatesId() {
        assertThrows(BadRequestException.class, () -> service.deleteRule(null));
        assertThrows(BadRequestException.class, () -> service.deleteRule(0L));
        assertThrows(BadRequestException.class, () -> service.deleteRule(-1L));
    }

    @Test
    void deleteRuleRejectsNotFound() {
        when(ruleDao.find(10L)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.deleteRule(10L));
    }

    @Test
    void deleteRuleRejectsInUseRuleWithConflict() {
        admin();
        Rule rule = new Rule();
        rule.setId(10L);
        when(ruleDao.find(10L)).thenReturn(Optional.of(rule));
        when(ruleDao.countActiveUsages(10L)).thenReturn(2L);

        ClientErrorException ex = assertThrows(ClientErrorException.class, () -> service.deleteRule(10L));
        assertEquals(409, ex.getResponse().getStatus());
        verify(ruleDao, never()).remove(any());
    }

    @Test
    void deleteRuleSoftDeletesWhenReferencedInRetiredVersionsOnly() {
        admin();
        Rule rule = new Rule();
        rule.setId(10L);
        when(ruleDao.find(10L)).thenReturn(Optional.of(rule));
        when(ruleDao.countActiveUsages(10L)).thenReturn(0L);
        when(ruleDao.countTotalUsages(10L)).thenReturn(3L);

        service.deleteRule(10L);

        assertTrue(rule.isRetired());
        verify(ruleDao).flush();
        verify(ruleDao, never()).remove(any());
        verify(ruleDao, never()).deleteRuleMedia(any());
    }

    @Test
    void deleteRuleHardDeletesWhenCompletelyUnused() {
        admin();
        Rule rule = new Rule();
        rule.setId(10L);
        when(ruleDao.find(10L)).thenReturn(Optional.of(rule));
        when(ruleDao.countActiveUsages(10L)).thenReturn(0L);
        when(ruleDao.countTotalUsages(10L)).thenReturn(0L);

        service.deleteRule(10L);

        assertFalse(rule.isRetired());
        verify(ruleDao).deleteRuleMedia(10L);
        verify(ruleDao).remove(rule);
        verify(ruleDao).flush();
    }
}
