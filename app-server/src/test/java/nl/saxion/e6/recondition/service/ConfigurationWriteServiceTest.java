package nl.saxion.e6.recondition.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.TypedQuery;
import jakarta.security.enterprise.SecurityContext;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.mapping.SectionWriteRequest;
import nl.saxion.e6.recondition.mapping.RuleWriteRequest;
import nl.saxion.e6.recondition.repository.RuleDao;
import nl.saxion.e6.recondition.repository.ConfigurationSectionDao;
import nl.saxion.e6.recondition.repository.ConfigSectionRuleDao;
import nl.saxion.e6.recondition.domain.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.ConfigurationSection;
import nl.saxion.e6.recondition.domain.ConfigurationSet;
import nl.saxion.e6.recondition.domain.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.domain.DeviceFamily;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.Rule;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.security.KeycloakJwtUserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfigurationWriteServiceTest {
    @Mock
    EntityManager em;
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
    SecurityIdentity identity;
    @Mock
    SecurityContext securityContext;
    @Mock
    KeycloakJwtUserMapper tokenMapper;
    @Mock
    JsonWebToken token;
    @Mock
    TypedQuery<Long> query;
    @InjectMocks
    ConfigurationWriteService service;

    private User activeUser() {
        User user = new User();
        user.setStatus(UserStatusType.ACTIVE);
        when(identity.getRealUser()).thenReturn(user);
        return user;
    }

    private void admin() {
        activeUser();
        when(securityContext.isCallerInRole("ADMINISTRATOR")).thenReturn(true);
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
        verifyNoInteractions(em, sets);
    }

    @Test
    void anonymousMissingAndInactiveUsersAreForbiddenEvenForAdmin() {
        when(identity.isAnonymous()).thenReturn(true, false, false);
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, null, ConfigSetScopeType.GLOBAL, "name"));
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, null, ConfigSetScopeType.GLOBAL, "name"));
        User user = new User();
        when(identity.getRealUser()).thenReturn(user);
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, null, ConfigSetScopeType.GLOBAL, "name"));
        verifyNoInteractions(em, sets, securityContext);
    }

    @Test
    void supervisorWithMatchingOrganizationAndRealmRoleCanUpdate() {
        User user = activeUser();
        user.setOrganization(organization(2, "org"));
        when(identity.getToken()).thenReturn(token);
        when(tokenMapper.extractOrganization(token)).thenReturn(organization(99, "org"));
        when(tokenMapper.extractRealmRoles(token)).thenReturn(Set.of("supervisor"));
        ConfigurationSet set = organizationSet();
        when(sets.find(5L)).thenReturn(Optional.of(set));
        var result = service.updateConfigurationSet(5L, "new", 0L);
        assertEquals(5L, result.id());
        assertEquals("new", result.displayName());
        assertEquals(0L, result.recordVersion());
        verify(sets).flush();
    }

    @Test
    void supervisorResourceRoleCanUpdate() {
        User user = activeUser();
        user.setOrganization(organization(2, "org"));
        when(identity.getToken()).thenReturn(token);
        when(tokenMapper.extractOrganization(token)).thenReturn(organization(3, "org"));
        when(tokenMapper.extractRealmRoles(token)).thenReturn(Set.of());
        when(tokenMapper.extractResourceRoles(token)).thenReturn(Set.of("SUPERVISOR"));
        when(sets.find(5L)).thenReturn(Optional.of(organizationSet()));
        service.updateConfigurationSet(5L, "new", 0L);
        verify(sets).flush();
    }

    @Test
    void deniesMissingOrMismatchedTokenOrganizationAndWrongTarget() {
        User user = activeUser();
        user.setOrganization(organization(2, "org"));
        when(identity.getToken()).thenReturn(token);
        when(tokenMapper.extractOrganization(token)).thenReturn(null, organization(3, "other"), organization(3, null), organization(3, "org"));
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.ORGANIZATION, "name"));
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.ORGANIZATION, "name"));
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.ORGANIZATION, "name"));
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, 3L, ConfigSetScopeType.ORGANIZATION, "name"));
        verifyNoInteractions(em, sets);
    }

    @Test
    void deniesDatabaseRoleWithoutTokenRoleAndDeniesGlobalSupervisor() {
        User user = activeUser();
        user.setOrganization(organization(2, "org"));
        user.setRoles(Set.of("SUPERVISOR"));
        when(identity.getToken()).thenReturn(token);
        when(tokenMapper.extractOrganization(token)).thenReturn(organization(2, "org"));
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.ORGANIZATION, "name"));
        assertThrows(ForbiddenException.class, () -> service.createConfigurationSet(1L, null, ConfigSetScopeType.GLOBAL, "name"));
        verifyNoInteractions(em, sets);
    }

    @Test
    void adminCreatesSetAndFlushes() {
        admin();
        DeviceType device = new DeviceType();
        when(em.find(DeviceType.class, 1L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(device);
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getSingleResult()).thenReturn(0L);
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
        verify(query, never()).setParameter(eq("organization"), any());
        verify(sets).flush();
    }

    @Test
    void missingReferencesAndDuplicateAreRejected() {
        admin();
        assertThrows(NotFoundException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.ORGANIZATION, "name"));
        when(em.find(DeviceType.class, 1L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(new DeviceType());
        assertThrows(NotFoundException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.ORGANIZATION, "name"));
        when(em.find(Organization.class, 2L)).thenReturn(organization(2, "org"));
        when(em.createQuery(anyString(), eq(Long.class))).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getSingleResult()).thenReturn(1L);
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.createConfigurationSet(1L, 2L, ConfigSetScopeType.ORGANIZATION, "name")).getResponse().getStatus());
        verify(sets, never()).save(any());
    }

    @Test
    void updateHandlesMissingStaleAndOptimisticConflict() {
        when(sets.find(5L)).thenReturn(Optional.empty(), Optional.of(organizationSet()));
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
        when(em.find(ConfigurationSet.class, 5L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(set);
        assertThrows(ForbiddenException.class, () -> service.createDraft(5L, 7L));
        verifyNoInteractions(versions);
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
        when(em.find(ConfigurationSet.class, 5L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(set);
        ConfigurationVersion source = new ConfigurationVersion();
        source.setConfigurationSet(set);
        ConfigurationSection section = new ConfigurationSection();
        section.setRequired(true);
        section.setSortOrder(8);
        Rule rule = new Rule();
        rule.setId(11L);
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
            Object value = invocation.getArgument(0);
            if (value instanceof ConfigurationSection copy) copy.setId(10L);
            return null;
        }).when(em).persist(any());
        var result = service.createDraft(5L, 7L);
        assertEquals(9L, result.id());
        assertEquals(3, result.versionNumber());
        ArgumentCaptor<ConfigurationVersion> draft = ArgumentCaptor.forClass(ConfigurationVersion.class);
        verify(versions).save(draft.capture());
        assertEquals(ConfigVersionStateType.DRAFT, draft.getValue().getStatus());
        ArgumentCaptor<Object> persisted = ArgumentCaptor.forClass(Object.class);
        verify(em, org.mockito.Mockito.times(2)).persist(persisted.capture());
        ConfigurationSection copy = (ConfigurationSection) persisted.getAllValues().get(0);
        ConfigSectionRule link = (ConfigSectionRule) persisted.getAllValues().get(1);
        assertSame(draft.getValue(), copy.getConfigurationVersion());
        assertEquals(8, copy.getSortOrder());
        assertEquals(true, copy.getRequired());
        assertSame(rule, link.getRule());
        assertSame(copy, link.getConfigurationSection());
        assertEquals(4, link.getSortOrder());
        assertEquals(10L, link.getId().configurationSectionId());
        assertSame(original, section.getRules().getFirst());
        verify(versions).flush();
    }

    private SectionWriteRequest sectionRequest(List<Long> ids, Integer token) {
        return new SectionWriteRequest("a", OverrideModeType.MERGE, true, 0, ids, token);
    }

    private RuleWriteRequest ruleRequest(RuleType type, Integer token) {
        return new RuleWriteRequest("key", type, "Name", null, java.util.Map.of("a", List.of("x")), "1", true, null, token);
    }

    @Test
    void ruleCreateScopesToSetAndCopiesMetadata() {
        admin();
        var draft = sectionDraft();
        var result = service.createRule(7L, ruleRequest(RuleType.SAFETY_GATE, null));
        ArgumentCaptor<Rule> saved = ArgumentCaptor.forClass(Rule.class);
        verify(ruleDao).save(saved.capture());
        assertSame(draft.getConfigurationSet().getOrganization(), saved.getValue().getOrganization());
        assertEquals("key", saved.getValue().getRuleKey());
        assertEquals(java.util.Map.of("a", List.of("x")), saved.getValue().getMetadata());
        assertEquals(0, result.recordVersion());
    }

    @Test
    void ruleUpdateReplacesAllLinksAndRejectsStaleAndIncompatibleRequests() {
        admin();
        sectionDraft();
        Rule original = new Rule();
        original.setId(1L);
        original.setRuleKey("key");
        original.setGlobal(true);
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setRuleType(RuleType.SAFETY_GATE);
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
        assertThrows(BadRequestException.class, () -> service.updateRule(7L, 1L, ruleRequest(RuleType.INSPECTION_POINT, 0)));
        doAnswer(invocation -> { ((Rule) invocation.getArgument(0)).setId(2L); return null; }).when(ruleDao).save(any());
        when(sections.incrementVersion(section, 0)).thenReturn(true);
        var result = service.updateRule(7L, 1L, ruleRequest(RuleType.SAFETY_GATE, 0));
        assertEquals(2L, result.id());
        verify(links).remove(link);
        ArgumentCaptor<ConfigSectionRule> replacement = ArgumentCaptor.forClass(ConfigSectionRule.class);
        verify(links).save(replacement.capture());
        assertEquals(7, replacement.getValue().getSortOrder());
        assertEquals(2L, replacement.getValue().getRule().getId());
        assertEquals("key", original.getRuleKey());
        verify(sections).incrementVersion(section, 0);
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
    void sectionRejectsForeignDefinitionAndWrongRuleType() {
        admin();
        sectionDraft();
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setSectionKey("a");
        definition.setRuleType(RuleType.SAFETY_GATE);
        definition.setOrganization(organization(3, "other"));
        when(em.find(ConfigSectionDefinition.class, "a")).thenReturn(definition);
        assertThrows(BadRequestException.class, () -> service.createSection(7L, sectionRequest(List.of(), null)));
        definition.setOrganization(null);
        Rule rule = new Rule();
        rule.setRuleType(RuleType.INSPECTION_POINT);
        rule.setGlobal(true);
        when(em.find(Rule.class, 1L)).thenReturn(rule);
        assertThrows(BadRequestException.class, () -> service.createSection(7L, sectionRequest(List.of(1L), null)));
        verify(sections, never()).save(any());
    }

    @Test
    void sectionRejectsMissingDuplicateForeignAndWrongFamilyReferences() {
        admin();
        ConfigurationVersion draft = sectionDraft();
        assertThrows(NotFoundException.class, () -> service.createSection(7L, sectionRequest(List.of(), null)));
        ConfigSectionDefinition definition = new ConfigSectionDefinition();
        definition.setSectionKey("a");
        definition.setRuleType(RuleType.SAFETY_GATE);
        when(em.find(ConfigSectionDefinition.class, "a")).thenReturn(definition);
        when(sections.definitionExists(7L, "a", null)).thenReturn(true, false);
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.createSection(7L, sectionRequest(List.of(), null))).getResponse().getStatus());
        assertThrows(NotFoundException.class, () -> service.createSection(7L, sectionRequest(List.of(1L), null)));
        Rule rule = new Rule();
        rule.setRuleType(RuleType.SAFETY_GATE);
        rule.setOrganization(organization(3, "other"));
        when(em.find(Rule.class, 1L)).thenReturn(rule);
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
        when(em.find(ConfigurationSet.class, 5L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(organizationSet());
        when(versions.nextVersionNumber(5L)).thenReturn(1).thenThrow(new ArithmeticException());
        assertEquals(1, service.createDraft(5L, null).versionNumber());
        assertEquals(409, assertThrows(ClientErrorException.class, () -> service.createDraft(5L, null)).getResponse().getStatus());
        verify(em, never()).persist(any());
    }
}
