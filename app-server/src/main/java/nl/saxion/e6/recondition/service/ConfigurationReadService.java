package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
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
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSectionDefinitionRead;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSectionRuleRead;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSetRead;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersionRead;
import nl.saxion.e6.recondition.api.v1.model.OverrideMode;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.Rule;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.ConfigSectionDefinitionDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.RuleDao;
import nl.saxion.e6.recondition.service.ConfigurationAuthorization.Access;

@ApplicationScoped
@Transactional
public class ConfigurationReadService {
  @Inject private ConfigurationSetDao setDao;
  @Inject private ConfigurationVersionDao versionDao;
  @Inject private RuleDao ruleDao;
  @Inject private ConfigSectionDefinitionDao sectionDefinitionDao;
  @Inject private ConfigurationAuthorization authorization;

  public List<ConfigurationSetRead> listSets() {
    Access access = authorization.access();
    return setDao.listVisible(access.admin(), access.organizationId()).stream().map(this::mapSet).toList();
  }

  public List<ConfigurationVersionRead> listVersions(Long setId) {
    Access access = authorization.access();
    ConfigurationSet set = setDao.find(setId).orElseThrow(NotFoundException::new);
    if (!authorization.setVisible(access, set)) throw new ForbiddenException();
    return versionDao.listBySet(setId).stream()
        .filter(v -> authorization.versionVisible(access, v)).map(v -> mapVersion(v, access)).toList();
  }

  public ConfigurationVersionRead getVersion(Long versionId) {
    Access access = authorization.access();
    ConfigurationVersion version = versionDao.find(versionId).orElseThrow(NotFoundException::new);
    if (!authorization.versionVisible(access, version)) throw new ForbiddenException();
    return mapVersion(version, access);
  }

  public List<ConfigurationSectionDefinitionRead> listSectionDefinitions(Long versionId) {
    Access access = authorization.access();
    ConfigurationVersion version = versionDao.find(versionId).orElseThrow(NotFoundException::new);
    if (!authorization.versionVisible(access, version)) throw new ForbiddenException();
    Organization owner = version.getConfigurationSet().getOrganization();
    return sectionDefinitionDao.listApplicable(owner == null ? null : owner.getId()).stream()
        .map(definition -> new ConfigurationSectionDefinitionRead()
            .key(definition.getSectionKey()).displayName(definition.getDisplayName())
            .phaseType(nl.saxion.e6.recondition.api.v1.model.WorkflowPhaseType.valueOf(definition.getPhaseType().name()))
            .organizationId(definition.getOrganization() == null ? null : definition.getOrganization().getId()))
        .toList();
  }

  public List<ConfigurationRuleRead> listRules(String scope, Long organizationId, Long deviceFamilyId, String ruleType) {
    return listRules(scope, organizationId, deviceFamilyId, ruleType, null);
  }

  public List<ConfigurationRuleRead> listRules(String scope, Long organizationId, Long deviceFamilyId, String ruleType, Boolean includeRetired) {
    Access access = authorization.access();
    if ((scope != null && !Set.of("GLOBAL", "ORGANIZATION").contains(scope))
        || (organizationId != null && organizationId <= 0)
        || (deviceFamilyId != null && deviceFamilyId <= 0)
        || (ruleType != null && !Set.of("SAFETY_GATE", "INSPECTION_POINT", "APPROVED_ACTION").contains(ruleType))
        || ("GLOBAL".equals(scope) && organizationId != null)) throw new BadRequestException();
    if (organizationId != null && !access.admin() && !Objects.equals(access.organizationId(), organizationId)) {
      throw new ForbiddenException();
    }
    return ruleDao.listVisible(access.admin(), access.organizationId(), scope, organizationId,
        deviceFamilyId, ruleType == null ? null : RuleType.valueOf(ruleType), includeRetired).stream()
        .map(this::mapRule).toList();
  }

  private ConfigurationSetRead mapSet(ConfigurationSet set) {
    return new ConfigurationSetRead().id(set.getId()).recordVersion(set.getVersion())
        .displayName(set.getDisplayName()).scopeType(ConfigSetScope.valueOf(set.getScopeType().name()))
        .deviceTypeId(set.getDeviceType() == null ? null : set.getDeviceType().getId())
        .deviceFamilyId(set.getDeviceFamily() == null ? null : set.getDeviceFamily().getId())
        .organizationId(set.getOrganization() == null ? null : set.getOrganization().getId());
  }

  private ConfigurationRuleRead mapRule(Rule rule) {
    return new ConfigurationRuleRead().id(rule.getId()).recordVersion(rule.getVersion())
        .ruleKey(rule.getRuleKey()).ruleType(nl.saxion.e6.recondition.api.v1.model.RuleType.valueOf(rule.getRuleType().name()))
        .displayName(rule.getDisplayName())
        .prompt(rule.getPrompt())
        .riskCharacteristicId(rule.getRiskCharacteristic() == null ? null : rule.getRiskCharacteristic().getId())
        .fixable(rule.getFixable()).correctiveAction(rule.getCorrectiveAction())
        .hazardousAnswer(rule.getHazardousAnswer() == null ? null : nl.saxion.e6.recondition.api.v1.model.HazardousAnswer.valueOf(rule.getHazardousAnswer().name()))
        .safetyPriority(rule.getSafetyPriority() == null ? null : nl.saxion.e6.recondition.api.v1.model.SafetyPriority.valueOf(rule.getSafetyPriority().name()))
        .photoRequired(rule.getPhotoRequired())
        .scrapOnFailure(rule.isScrapOnFailure())
        .handlingInstructions(rule.getHandlingInstructions())
        .retired(rule.isRetired())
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
        .familyOnlyStart(version.getConfigurationSet().getDeviceFamily() == null ? null : version.getFamilyOnlyStart())
        .typeUsesFamily(version.getConfigurationSet().getDeviceType() == null ? null : version.getTypeUsesFamily())
        .effectiveFrom(version.getEffectiveFrom() == null ? null : version.getEffectiveFrom().atOffset(ZoneOffset.UTC))
        .effectiveTo(version.getEffectiveTo() == null ? null : version.getEffectiveTo().atOffset(ZoneOffset.UTC))
        .changeSummary(version.getChangeSummary()).metadata(version.getMetadata()).sections(sections);
  }

  private ConfigurationSectionRead mapSection(ConfigurationSection section, ConfigurationSet set, Access access) {
    Organization definitionOwner = section.getSectionDefinition().getOrganization();
    if (!authorization.ownerVisible(access, definitionOwner) || (definitionOwner != null
        && (set.getOrganization() == null
            || !Objects.equals(set.getOrganization().getId(), definitionOwner.getId())))) {
      throw new ForbiddenException();
    }
    for (var link : section.getRules()) {
      Organization owner = link.getRule().getOrganization();
      if (!authorization.ownerVisible(access, owner) || (owner != null && (set.getOrganization() == null
          || !Objects.equals(set.getOrganization().getId(), owner.getId())))) {
        throw new ForbiddenException();
      }
    }
    var links = section.getRules().stream()
        .sorted(Comparator.comparing(nl.saxion.e6.recondition.domain.entity.ConfigSectionRule::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder())))
        .map(link -> new ConfigurationSectionRuleRead().sortOrder(link.getSortOrder()).scoreWeight(link.getScoreWeight()).rule(mapRule(link.getRule())))
        .toList();
    return new ConfigurationSectionRead().id(section.getId()).recordVersion(section.getVersion())
        .sectionDefinitionKey(section.getSectionDefinition().getSectionKey())
        .overrideMode(OverrideMode.valueOf(section.getOverrideMode().name())).required(section.getRequired())
        .scoreLowerCutoff(section.getScoreLowerCutoff()).scoreUpperCutoff(section.getScoreUpperCutoff())
        .scrapOnAllScoredRulesFail(section.getScrapOnAllScoredRulesFail())
        .sortOrder(section.getSortOrder()).rules(links);
  }
}