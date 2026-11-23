package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.security.enterprise.SecurityContext;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import nl.saxion.e6.recondition.api.v1.model.ConfigSetScope;
import nl.saxion.e6.recondition.api.v1.model.ConfigVersionState;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationRuleRead;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSectionRead;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSectionRuleRead;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSetRead;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersionRead;
import nl.saxion.e6.recondition.api.v1.model.OverrideMode;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.ConfigurationSection;
import nl.saxion.e6.recondition.domain.ConfigurationSet;
import nl.saxion.e6.recondition.domain.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.Rule;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.security.KeycloakJwtUserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;

@ApplicationScoped
@Transactional
public class ConfigurationReadService {
  @Inject private EntityManager em;
  @Inject private SecurityIdentity identity;
  @Inject private SecurityContext securityContext;
  @Inject private KeycloakJwtUserMapper tokenMapper;

  private record Access(boolean admin, Long organizationId) {}

  private Access access() {
    var user = identity.getRealUser();
    if (identity.isAnonymous() || user == null || user.getStatus() != UserStatusType.ACTIVE) {
      throw new ForbiddenException();
    }
    if (securityContext.isCallerInRole("ADMINISTRATOR")) {
      return new Access(true, null);
    }
    Organization persisted = user.getOrganization();
    Organization token = tokenMapper.extractOrganization(identity.getToken());
    Long organizationId = null;
    if (persisted != null && persisted.getId() != null && persisted.getManagedId() != null
        && !persisted.getManagedId().isBlank() && token != null
        && Objects.equals(persisted.getManagedId(), token.getManagedId())) {
      organizationId = persisted.getId();
    }
    return new Access(false, organizationId);
  }

  private boolean ownerVisible(Access access, Organization owner) {
    return access.admin() || owner == null
        || (access.organizationId() != null && Objects.equals(access.organizationId(), owner.getId()));
  }

  private boolean setVisible(Access access, ConfigurationSet set) {
    if (access.admin()) return true;
    if (set.getScopeType() == ConfigSetScopeType.GLOBAL) return set.getOrganization() == null;
    return set.getScopeType() == ConfigSetScopeType.ORGANIZATION
        && set.getOrganization() != null && ownerVisible(access, set.getOrganization());
  }

  private boolean versionVisible(Access access, ConfigurationVersion version) {
    return setVisible(access, version.getConfigurationSet())
        && (access.admin() || version.getStatus() != ConfigVersionStateType.DRAFT
            || version.getConfigurationSet().getScopeType() == ConfigSetScopeType.ORGANIZATION);
  }

  public List<ConfigurationSetRead> listSets() {
    Access access = access();
    String jpql = "select s from ConfigurationSet s";
    if (!access.admin() && access.organizationId() != null) jpql += " left join s.organization owner";
    if (!access.admin()) {
      jpql += " where (s.scopeType = :globalScope and s.organization is null)";
      if (access.organizationId() != null) {
        jpql += " or (s.scopeType = :organizationScope and owner.id = :accessOrganizationId)";
      }
    }
    var query = em.createQuery(jpql + " order by s.id", ConfigurationSet.class);
    if (!access.admin()) {
      query.setParameter("globalScope", ConfigSetScopeType.GLOBAL);
      if (access.organizationId() != null) {
        query.setParameter("organizationScope", ConfigSetScopeType.ORGANIZATION);
        query.setParameter("accessOrganizationId", access.organizationId());
      }
    }
    return query.getResultList().stream().map(this::mapSet).toList();
  }

  public List<ConfigurationVersionRead> listVersions(Long setId) {
    Access access = access();
    ConfigurationSet set = em.find(ConfigurationSet.class, setId);
    if (set == null) throw new NotFoundException();
    if (!setVisible(access, set)) throw new ForbiddenException();
    return em.createQuery("select v from ConfigurationVersion v where v.configurationSet.id = :id order by v.versionNumber", ConfigurationVersion.class)
        .setParameter("id", setId).getResultList().stream()
        .filter(v -> versionVisible(access, v)).map(v -> mapVersion(v, access)).toList();
  }

  public ConfigurationVersionRead getVersion(Long versionId) {
    Access access = access();
    ConfigurationVersion version = em.find(ConfigurationVersion.class, versionId);
    if (version == null) throw new NotFoundException();
    if (!versionVisible(access, version)) throw new ForbiddenException();
    return mapVersion(version, access);
  }

  public List<ConfigurationRuleRead> listRules(String scope, Long organizationId, Long deviceFamilyId, String ruleType) {
    Access access = access();
    if ((scope != null && !Set.of("GLOBAL", "ORGANIZATION").contains(scope))
        || (organizationId != null && organizationId <= 0)
        || (deviceFamilyId != null && deviceFamilyId <= 0)
        || (ruleType != null && !Set.of("SAFETY_GATE", "INSPECTION_POINT", "APPROVED_ACTION").contains(ruleType))
        || ("GLOBAL".equals(scope) && organizationId != null)) throw new BadRequestException();
    if (organizationId != null && !access.admin() && !Objects.equals(access.organizationId(), organizationId)) {
      throw new ForbiddenException();
    }
    var predicates = new java.util.ArrayList<String>();
    if (!access.admin()) {
      predicates.add(access.organizationId() == null ? "r.organization is null"
          : "(r.organization is null or owner.id = :accessOrganizationId)");
    }
    if ("GLOBAL".equals(scope)) predicates.add("r.organization is null");
    if ("ORGANIZATION".equals(scope)) predicates.add("r.organization is not null");
    if (organizationId != null) predicates.add("owner.id = :organizationId");
    if (deviceFamilyId != null) predicates.add("r.deviceFamily.id = :deviceFamilyId");
    if (ruleType != null) predicates.add("r.ruleType = :ruleType");
    String jpql = "select r from Rule r";
    if ((!access.admin() && access.organizationId() != null) || organizationId != null) {
      jpql += " left join r.organization owner";
    }
    if (!predicates.isEmpty()) jpql += " where " + String.join(" and ", predicates);
    var query = em.createQuery(jpql + " order by r.id", Rule.class);
    if (!access.admin() && access.organizationId() != null) query.setParameter("accessOrganizationId", access.organizationId());
    if (organizationId != null) query.setParameter("organizationId", organizationId);
    if (deviceFamilyId != null) query.setParameter("deviceFamilyId", deviceFamilyId);
    if (ruleType != null) query.setParameter("ruleType", RuleType.valueOf(ruleType));
    return query.getResultList().stream().map(this::mapRule).toList();
  }

  private ConfigurationSetRead mapSet(ConfigurationSet set) {
    return new ConfigurationSetRead().id(set.getId()).recordVersion(set.getVersion())
        .displayName(set.getDisplayName()).scopeType(ConfigSetScope.valueOf(set.getScopeType().name()))
        .deviceTypeId(set.getDeviceType().getId())
        .organizationId(set.getOrganization() == null ? null : set.getOrganization().getId());
  }

  private ConfigurationRuleRead mapRule(Rule rule) {
    return new ConfigurationRuleRead().id(rule.getId()).recordVersion(rule.getVersion())
        .ruleKey(rule.getRuleKey()).ruleType(nl.saxion.e6.recondition.api.v1.model.RuleType.valueOf(rule.getRuleType().name()))
        .schemaVersion(rule.getSchemaVersion()).displayName(rule.getDisplayName())
        .description(rule.getDescription()).metadata(rule.getMetadata()).global(rule.isGlobal())
        .organizationId(rule.getOrganization() == null ? null : rule.getOrganization().getId())
        .deviceFamilyId(rule.getDeviceFamily() == null ? null : rule.getDeviceFamily().getId());
  }

  private ConfigurationVersionRead mapVersion(ConfigurationVersion version, Access access) {
    var sections = version.getConfigurationSections().stream()
        .sorted(Comparator.comparing(ConfigurationSection::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder())))
        .map(section -> mapSection(section, version.getConfigurationSet(), access)).toList();
    return new ConfigurationVersionRead().id(version.getId()).recordVersion(version.getVersion())
        .configurationSetId(version.getConfigurationSet().getId()).versionNumber(version.getVersionNumber())
        .status(ConfigVersionState.valueOf(version.getStatus().name())).schemaVersion(version.getSchemaVersion())
        .effectiveFrom(version.getEffectiveFrom() == null ? null : version.getEffectiveFrom().atOffset(ZoneOffset.UTC))
        .effectiveTo(version.getEffectiveTo() == null ? null : version.getEffectiveTo().atOffset(ZoneOffset.UTC))
        .changeSummary(version.getChangeSummary()).metadata(version.getMetadata()).sections(sections);
  }

  private ConfigurationSectionRead mapSection(ConfigurationSection section, ConfigurationSet set, Access access) {
    for (var link : section.getRules()) {
      Organization owner = link.getRule().getOrganization();
      if (!ownerVisible(access, owner) || (owner != null && (set.getOrganization() == null
          || !Objects.equals(set.getOrganization().getId(), owner.getId())))) {
        throw new ForbiddenException();
      }
    }
    var links = section.getRules().stream()
        .sorted(Comparator.comparing(nl.saxion.e6.recondition.domain.ConfigSectionRule::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder())))
        .map(link -> new ConfigurationSectionRuleRead().sortOrder(link.getSortOrder()).rule(mapRule(link.getRule())))
        .toList();
    return new ConfigurationSectionRead().id(section.getId()).recordVersion(section.getVersion())
        .sectionDefinitionKey(section.getSectionDefinition().getSectionKey())
        .overrideMode(OverrideMode.valueOf(section.getOverrideMode().name())).required(section.getRequired())
        .sortOrder(section.getSortOrder()).rules(links);
  }
}