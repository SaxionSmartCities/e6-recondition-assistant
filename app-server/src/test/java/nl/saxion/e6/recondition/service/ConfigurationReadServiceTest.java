package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import java.util.List;
import nl.saxion.e6.recondition.domain.*;
import nl.saxion.e6.recondition.domain.entity.*;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.ConfigSectionDefinitionDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.RuleDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConfigurationReadServiceTest {
  @Mock EntityManager em;
  @Mock SecurityIdentity identity;
  @Mock TypedQuery<Rule> rules;
  @Mock TypedQuery<ConfigurationSet> sets;
  @Mock TypedQuery<ConfigurationVersion> versions;
  @Mock TypedQuery<ConfigSectionDefinition> definitions;
  @InjectMocks ConfigurationReadService service;

  @BeforeEach
  void setUp() throws Exception {
    ConfigurationSetDao setDao = new ConfigurationSetDao();
    ConfigurationVersionDao versionDao = new ConfigurationVersionDao();
    RuleDao ruleDao = new RuleDao();
    ConfigSectionDefinitionDao definitionDao = new ConfigSectionDefinitionDao();
    inject(setDao, "em", em);
    inject(versionDao, "em", em);
    inject(ruleDao, "em", em);
    inject(definitionDao, "em", em);
    inject(service, "setDao", setDao);
    inject(service, "versionDao", versionDao);
    inject(service, "ruleDao", ruleDao);
    inject(service, "sectionDefinitionDao", definitionDao);
    ConfigurationAuthorization authorization = new ConfigurationAuthorization();
    var identityField = ConfigurationAuthorization.class.getDeclaredField("identity");
    identityField.setAccessible(true);
    identityField.set(authorization, identity);
    var authorizationField = ConfigurationReadService.class.getDeclaredField("authorization");
    authorizationField.setAccessible(true);
    authorizationField.set(service, authorization);
  }

  private static void inject(Object target, String name, Object value) throws Exception {
    var field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }

  private Organization org(long id, String managed) {
    Organization org = new Organization();
    org.setId(id);
    org.setManagedId(managed);
    return org;
  }

  private User user(Organization persisted) {
    User user = new User();
    user.setStatus(UserStatusType.ACTIVE);
    user.setOrganization(persisted);
    user.setRoles(java.util.Set.of("SUPERVISOR"));
    when(identity.getRealUser()).thenReturn(user);
    return user;
  }

  private ConfigurationSet set(ConfigSetScopeType scope, Organization owner) {
    ConfigurationSet set = new ConfigurationSet();
    set.setId(1L);
    set.setScopeType(scope);
    set.setOrganization(owner);
    return set;
  }

  private ConfigurationVersion version(ConfigurationSet set, ConfigVersionStateType state) {
    ConfigurationVersion version = new ConfigurationVersion();
    version.setId(2L);
    version.setConfigurationSet(set);
    version.setVersionNumber(3);
    version.setStatus(state);
    return version;
  }

  private Rule rule(long id, Organization owner) {
    Rule rule = new Rule();
    rule.setId(id);
    rule.setOrganization(owner);
    rule.setRuleKey("key" + id);
    rule.setDisplayName("rule" + id);
    rule.setRuleType(RuleType.SAFETY_GATE);
    return rule;
  }

  private ConfigSectionRule link(Rule rule, int order) {
    ConfigSectionRule link = new ConfigSectionRule();
    link.setRule(rule);
    link.setSortOrder(order);
    return link;
  }

  private ConfigurationSection section(long id, int order, List<ConfigSectionRule> links) {
    ConfigurationSection section = new ConfigurationSection();
    section.setId(id);
    section.setSortOrder(order);
    section.setOverrideMode(OverrideModeType.REPLACE);
    ConfigSectionDefinition definition = new ConfigSectionDefinition();
    definition.setSectionKey("section" + id);
    section.setSectionDefinition(definition);
    section.setRules(links);
    return section;
  }

  @Test
  void sectionDefinitionsRequireVersionAccessBeforeQuerying() {
    assertThrows(ForbiddenException.class, () -> service.listSectionDefinitions(2L));
    user(org(1, "own"));
    assertThrows(NotFoundException.class, () -> service.listSectionDefinitions(2L));
    when(em.find(ConfigurationVersion.class, 2L)).thenReturn(
        version(set(ConfigSetScopeType.ORGANIZATION, org(2, "other")), ConfigVersionStateType.DRAFT));
    assertThrows(ForbiddenException.class, () -> service.listSectionDefinitions(2L));
    verify(em, never()).createQuery(anyString(), eq(ConfigSectionDefinition.class));
  }

  @Test
  void sectionDefinitionsUseVersionOwnerEvenForAdmin() {
    User admin = user(org(1, "own"));
    admin.setRoles(java.util.Set.of("ADMINISTRATOR"));
    Organization owner = org(2, "other");
    when(em.find(ConfigurationVersion.class, 2L)).thenReturn(
        version(set(ConfigSetScopeType.ORGANIZATION, owner), ConfigVersionStateType.DRAFT));
    when(em.createQuery(anyString(), eq(ConfigSectionDefinition.class))).thenReturn(definitions);
    when(definitions.setParameter("organizationId", 2L)).thenReturn(definitions);
    ConfigSectionDefinition global = new ConfigSectionDefinition();
    global.setSectionKey("global");
    global.setDisplayName("Global");
    global.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.SAFETY_CHECK);
    ConfigSectionDefinition local = new ConfigSectionDefinition();
    local.setSectionKey("local");
    local.setDisplayName("Local");
    local.setPhaseType(nl.saxion.e6.recondition.domain.WorkflowPhaseType.ACTION);
    local.setOrganization(owner);
    when(definitions.getResultList()).thenReturn(List.of(global, local));
    var result = service.listSectionDefinitions(2L);
    assertEquals(List.of("global", "local"), result.stream().map(d -> d.getKey()).toList());
    assertEquals("Global", result.getFirst().getDisplayName());
    assertNull(result.getFirst().getOrganizationId());
    assertEquals(2L, result.getLast().getOrganizationId());
    assertEquals("ACTION", result.getLast().getPhaseType().name());
    verify(em).createQuery(argThat(q -> q.contains("d.organization is null or d.organization.id = :organizationId")
        && q.contains("order by d.sectionKey")), eq(ConfigSectionDefinition.class));
    verify(definitions).setParameter("organizationId", 2L);
  }

  @Test
  void ownOrganizationDraftCatalogIsAccessible() {
    Organization owner = org(1, "own");
    user(owner);
    when(em.find(ConfigurationVersion.class, 2L)).thenReturn(
        version(set(ConfigSetScopeType.ORGANIZATION, owner), ConfigVersionStateType.DRAFT));
    when(em.createQuery(anyString(), eq(ConfigSectionDefinition.class))).thenReturn(definitions);
    when(definitions.setParameter("organizationId", 1L)).thenReturn(definitions);
    assertTrue(service.listSectionDefinitions(2L).isEmpty());
    verify(definitions).setParameter("organizationId", 1L);
  }

  @Test
  void globalVersionCatalogOnlyQueriesGlobalDefinitions() {
    user(org(1, "own"));
    when(em.find(ConfigurationVersion.class, 2L)).thenReturn(
        version(set(ConfigSetScopeType.GLOBAL, null), ConfigVersionStateType.PUBLISHED));
    when(em.createQuery(anyString(), eq(ConfigSectionDefinition.class))).thenReturn(definitions);
    assertTrue(service.listSectionDefinitions(2L).isEmpty());
    verify(em).createQuery("select d from ConfigSectionDefinition d where d.organization is null order by d.sectionKey", ConfigSectionDefinition.class);
    verify(definitions, never()).setParameter(anyString(), any());
  }

  @Test
  void rejectsInactiveAndMissingRecords() {
    assertThrows(ForbiddenException.class, () -> service.getVersion(1L));
    user(null);
    assertThrows(NotFoundException.class, () -> service.getVersion(1L));
    assertThrows(NotFoundException.class, () -> service.listVersions(1L));
  }

  @Test
  void draftsAndOrganizationRequireTrustedIdentity() {
    Organization own = org(1, "own");
    User user = user(org(9, "different"));
    when(em.find(ConfigurationVersion.class, 2L)).thenReturn(version(set(ConfigSetScopeType.ORGANIZATION, own), ConfigVersionStateType.DRAFT));
    assertThrows(ForbiddenException.class, () -> service.getVersion(2L));
    when(em.find(ConfigurationVersion.class, 3L)).thenReturn(version(set(ConfigSetScopeType.GLOBAL, null), ConfigVersionStateType.DRAFT));
    assertThrows(ForbiddenException.class, () -> service.getVersion(3L));
    user.setRoles(java.util.Set.of("ADMINISTRATOR"));
    assertEquals(2L, service.getVersion(3L).getId());
  }

  @Test
  void ordersNestedData() {
    Organization own = org(1, "own");
    user(own);
    ConfigurationVersion version = version(set(ConfigSetScopeType.ORGANIZATION, own), ConfigVersionStateType.DRAFT);
    version.setConfigurationSections(List.of(section(2, 2, List.of()), section(1, 1,
        List.of(link(rule(2, own), 2), link(rule(1, null), 1)))));
    when(em.find(ConfigurationVersion.class, 2L)).thenReturn(version);
    var result = service.getVersion(2L);
    assertEquals(List.of(1L, 2L), result.getSections().stream().map(s -> s.getId()).toList());
    assertEquals(List.of(1L, 2L), result.getSections().getFirst().getRules().stream().map(l -> l.getRule().getId()).toList());
    assertEquals(0, result.getRecordVersion());
  }

  @Test
  void rejectsForeignSectionDefinitionInDirectVersionRead() {
    Organization own = org(1, "own");
    user(own);
    ConfigurationVersion version = version(set(ConfigSetScopeType.ORGANIZATION, own), ConfigVersionStateType.DRAFT);
    ConfigurationSection section = section(1, 0, List.of());
    section.getSectionDefinition().setOrganization(org(2, "other"));
    version.setConfigurationSections(List.of(section));
    when(em.find(ConfigurationVersion.class, 2L)).thenReturn(version);
    assertThrows(ForbiddenException.class, () -> service.getVersion(2L));
  }

  @Test
  void rejectsCrossOrganizationLinksEvenForAdmin() {
    Organization own = org(1, "own");
    User user = user(own);
    ConfigurationVersion version = version(set(ConfigSetScopeType.ORGANIZATION, own), ConfigVersionStateType.DRAFT);
    version.setConfigurationSections(List.of(section(1, 1, List.of(link(rule(3, org(2, "other")), 0)))));
    when(em.find(ConfigurationVersion.class, 2L)).thenReturn(version);
    assertThrows(ForbiddenException.class, () -> service.getVersion(2L));
    user.setRoles(java.util.Set.of("ADMINISTRATOR"));
    assertThrows(ForbiddenException.class, () -> service.getVersion(2L));
  }

  @Test
  void rejectsInaccessibleLinkInVersionListing() {
    Organization own = org(1, "own");
    user(own);
    ConfigurationSet set = set(ConfigSetScopeType.ORGANIZATION, own);
    ConfigurationVersion version = version(set, ConfigVersionStateType.DRAFT);
    version.setConfigurationSections(List.of(section(1, 1, List.of(link(rule(3, org(2, "other")), 0)))));
    when(em.find(ConfigurationSet.class, 1L)).thenReturn(set);
    when(em.createQuery(anyString(), eq(ConfigurationVersion.class))).thenReturn(versions);
    when(versions.setParameter("id", 1L)).thenReturn(versions);
    when(versions.getResultList()).thenReturn(List.of(version));
    assertThrows(ForbiddenException.class, () -> service.listVersions(1L));
  }

  @Test
  void setQueryRestrictsTrustedOrganization() {
    Organization own = org(1, "own");
    user(own);
    when(em.createQuery(anyString(), eq(ConfigurationSet.class))).thenReturn(sets);
    service.listSets();
    verify(em).createQuery(argThat(q -> q.contains("left join s.organization owner")
        && q.contains("s.organization is null") && q.contains("owner.id = :accessOrganizationId")), eq(ConfigurationSet.class));
    verify(sets).setParameter("globalScope", ConfigSetScopeType.GLOBAL);
    verify(sets).setParameter("organizationScope", ConfigSetScopeType.ORGANIZATION);
    verify(sets).setParameter("accessOrganizationId", 1L);
  }

  @Test
  void validatesAndFiltersRules() {
    Organization own = org(1, "own");
    user(own);
    assertThrows(BadRequestException.class, () -> service.listRules("BAD", null, null, null));
    assertThrows(BadRequestException.class, () -> service.listRules(null, null, -1L, null));
    assertThrows(BadRequestException.class, () -> service.listRules(null, null, null, "BAD"));
    assertThrows(ForbiddenException.class, () -> service.listRules(null, 2L, null, null));
    when(em.createQuery(anyString(), eq(Rule.class))).thenReturn(rules);
    when(rules.getResultList()).thenReturn(List.of(rule(2, own)));
    assertEquals(List.of(2L), service.listRules("ORGANIZATION", 1L, 4L, "SAFETY_GATE").stream().map(r -> r.getId()).toList());
    verify(em).createQuery(argThat(q -> q.contains("r.organization is null") && q.contains("owner.id = :")
        && q.contains("r.organization is not null") && q.contains("r.deviceFamily.id = :")
        && q.contains("r.ruleType = :")), eq(Rule.class));
    verify(rules).setParameter("accessOrganizationId", 1L);
    verify(rules).setParameter("organizationId", 1L);
    verify(rules).setParameter("deviceFamilyId", 4L);
    verify(rules).setParameter("ruleType", RuleType.SAFETY_GATE);
  }

  @Test
  void readsOnlyTheFlagForTheVersionTarget() {
    user(null).setRoles(java.util.Set.of("ADMINISTRATOR"));
    ConfigurationSet set = set(ConfigSetScopeType.GLOBAL, null);
    set.setDeviceFamily(new DeviceFamily());
    ConfigurationVersion version = version(set, ConfigVersionStateType.DRAFT);
    version.setFamilyOnlyStart(false);
    version.setTypeUsesFamily(false);
    when(em.find(ConfigurationVersion.class, 2L)).thenReturn(version);
    var family = service.getVersion(2L);
    assertEquals(false, family.getFamilyOnlyStart());
    assertNull(family.getTypeUsesFamily());
    set.setDeviceFamily(null);
    set.setDeviceType(new DeviceType());
    var type = service.getVersion(2L);
    assertNull(type.getFamilyOnlyStart());
    assertEquals(false, type.getTypeUsesFamily());
  }

  @Test
  void readsRuleTypeDefaultResponses() {
    Organization own = org(1, "own");
    user(own);
    Rule defaults = rule(1, own);
    Rule overridden = rule(2, own);
    overridden.setLockedOutcomeMessage("Contact support");
    overridden.setLockJobOnUnacceptableOutcome(true);
    overridden.setRuleType(RuleType.INSPECTION_POINT);
    when(em.createQuery(anyString(), eq(Rule.class))).thenReturn(rules);
    when(rules.getResultList()).thenReturn(List.of(defaults, overridden));
    var result = service.listRules(null, null, null, null);
    assertFalse(result.getFirst().getLockJobOnUnacceptableOutcome());
    assertTrue(result.getLast().getLockJobOnUnacceptableOutcome());
    assertEquals("Contact support", result.getLast().getLockedOutcomeMessage());
    assertNull(result.getFirst().getLockedOutcomeMessage());
    assertEquals(defaults.getRuleKey(), result.getFirst().getRuleKey());
    assertEquals(overridden.getRuleKey(), result.getLast().getRuleKey());
  }

  @Test
  void listQueriesEnforceAccessAndAdminCanSeeAll() {
    User user = user(null);
    when(em.createQuery(anyString(), eq(ConfigurationSet.class))).thenReturn(sets);
    when(em.createQuery(anyString(), eq(Rule.class))).thenReturn(rules);
    service.listSets();
    service.listRules(null, null, null, null);
    verify(em).createQuery(argThat(q -> q.contains("s.scopeType") && q.contains("s.organization is null")), eq(ConfigurationSet.class));
    verify(em).createQuery(argThat(q -> q.contains("r.organization is null")), eq(Rule.class));
    user.setRoles(java.util.Set.of("ADMINISTRATOR"));
    service.listSets();
    service.listRules(null, null, null, null);
    verify(em).createQuery("select s from ConfigurationSet s order by s.id", ConfigurationSet.class);
    verify(em).createQuery("select r from Rule r order by r.id", Rule.class);
  }
}