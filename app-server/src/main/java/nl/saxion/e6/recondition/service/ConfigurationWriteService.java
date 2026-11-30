package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRuleId;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.PhotoRequiredType;
import nl.saxion.e6.recondition.domain.UnacceptableOutcomeType;
import nl.saxion.e6.recondition.domain.entity.Rule;
import nl.saxion.e6.recondition.service.dto.ConfigurationSetWriteResult;
import nl.saxion.e6.recondition.service.dto.DraftVersionWriteResult;
import nl.saxion.e6.recondition.service.dto.SectionWriteRequest;
import nl.saxion.e6.recondition.service.dto.SectionWriteResult;
import nl.saxion.e6.recondition.service.dto.RuleWriteRequest;
import nl.saxion.e6.recondition.service.dto.RuleWriteResult;
import nl.saxion.e6.recondition.repository.ConfigSectionRuleDao;
import nl.saxion.e6.recondition.repository.ConfigSectionDefinitionDao;
import nl.saxion.e6.recondition.repository.ConfigurationSectionDao;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.RuleDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.DeviceFamilyDao;
import nl.saxion.e6.recondition.repository.OrganizationDao;

import java.util.Objects;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Arrays;

@ApplicationScoped
@Transactional
public class ConfigurationWriteService {
    public record RuleExecutionSettings(
            Boolean lockJobOnUnacceptableOutcome, Boolean fixable, String correctiveAction, PhotoRequiredType photoRequired,
            List<UnacceptableOutcomeType> unacceptableResponseOverride, boolean resetUnacceptableResponseOverride) {
        public RuleExecutionSettings(Boolean lockJobOnUnacceptableOutcome, Boolean fixable, String correctiveAction, PhotoRequiredType photoRequired) {
            this(lockJobOnUnacceptableOutcome, fixable, correctiveAction, photoRequired, null, false);
        }
    }
    @Inject
    private DeviceTypeDao deviceTypes;
    @Inject
    private DeviceFamilyDao deviceFamilies;
    @Inject
    private OrganizationDao organizations;
    @Inject
    private ConfigSectionDefinitionDao definitions;
    @Inject
    private ConfigurationSetDao sets;
    @Inject
    private ConfigurationVersionDao versions;
    @Inject
    private ConfigurationSectionDao sections;
    @Inject
    private ConfigSectionRuleDao links;
    @Inject
    private RuleDao ruleDao;
    @Inject
    private ConfigurationAuthorization authorization;

    public ConfigurationSetWriteResult createConfigurationSet(
            Long deviceTypeId, Long organizationId, ConfigSetScopeType scope, String name) {
        if (deviceTypeId == null || deviceTypeId <= 0 || name == null || name.isBlank()
                || scope == null || scope == ConfigSetScopeType.SITE
                || (scope == ConfigSetScopeType.GLOBAL && organizationId != null)
                || (scope == ConfigSetScopeType.ORGANIZATION && (organizationId == null || organizationId <= 0))) {
            throw new BadRequestException("Invalid configuration set");
        }
        authorization.authorize(scope, organizationId);
        DeviceType device = deviceTypes.findForUpdate(deviceTypeId)
                .orElseThrow(() -> new NotFoundException("Device type not found"));
        Organization organization = organizationId == null ? null : organizations.find(organizationId)
                .orElseThrow(() -> new NotFoundException("Organization not found"));
        if (sets.exists(deviceTypeId, organizationId, scope)) {
            throw conflict();
        }
        ConfigurationSet set = new ConfigurationSet();
        set.setDeviceType(device);
        set.setOrganization(organization);
        set.setScopeType(scope);
        set.setDisplayName(name);
        sets.save(set);
        sets.flush();
        return result(set);
    }

    public ConfigurationSetWriteResult updateConfigurationSet(Long id, String name, Long version) {
        if (id == null || id <= 0 || name == null || name.isBlank() || version == null || version < 0) {
            throw new BadRequestException("Invalid configuration set update");
        }
        ConfigurationSet set = sets.find(id).orElseThrow(() -> new NotFoundException("Configuration set not found"));
        authorization.authorize(set.getScopeType(), set.getOrganization() == null ? null : set.getOrganization().getId());
        if (set.getVersion() != version) {
            throw conflict();
        }
        set.setDisplayName(name);
        try {
            sets.flush();
        } catch (OptimisticLockException ex) {
            throw conflict();
        }
        return result(set);
    }

    public DraftVersionWriteResult createDraft(Long setId, Long sourceVersionId) {
        if (setId == null || setId <= 0 || (sourceVersionId != null && sourceVersionId <= 0)) {
            throw new BadRequestException("Invalid draft request");
        }
        ConfigurationSet set = sets.findForUpdate(setId)
                .orElseThrow(() -> new NotFoundException("Configuration set not found"));
        authorization.authorize(set.getScopeType(), set.getOrganization() == null ? null : set.getOrganization().getId());
        ConfigurationVersion source = null;
        if (sourceVersionId != null) {
            source = versions.findForUpdate(sourceVersionId)
                    .orElseThrow(() -> new NotFoundException("Source version not found"));
            if (!Objects.equals(setId, source.getConfigurationSet().getId())) {
                throw new BadRequestException("Source version belongs to another configuration set");
            }
        }
        int number;
        try {
            number = versions.nextVersionNumber(setId);
        } catch (ArithmeticException ex) {
            throw conflict();
        }
        ConfigurationVersion draft = new ConfigurationVersion();
        draft.setConfigurationSet(set);
        draft.setVersionNumber(number);
        draft.setStatus(ConfigVersionStateType.DRAFT);
        versions.save(draft);
        if (source != null) {
            for (ConfigurationSection original : source.getConfigurationSections()) {
                checkOrganization(set, original.getSectionDefinition().getOrganization());
                for (ConfigSectionRule originalLink : original.getRules()) {
                    checkOrganization(set, originalLink.getRule().getOrganization());
                }
                ConfigurationSection copy = new ConfigurationSection();
                copy.setConfigurationVersion(draft);
                copy.setSectionDefinition(original.getSectionDefinition());
                copy.setOverrideMode(original.getOverrideMode());
                copy.setRequired(original.getRequired());
                copy.setSortOrder(original.getSortOrder());
                sections.save(copy);
                for (ConfigSectionRule originalLink : original.getRules()) {
                    ConfigSectionRule link = new ConfigSectionRule();
                    link.setConfigurationSection(copy);
                    link.setRule(originalLink.getRule());
                    link.setSortOrder(originalLink.getSortOrder());
                    link.setId(new ConfigSectionRuleId(copy.getId(), originalLink.getRule().getId()));
                    links.save(link);
                }
            }
        }
        versions.flush();
        return new DraftVersionWriteResult(draft.getId(), draft.getVersionNumber());
    }

    public SectionWriteResult createSection(Long versionId, SectionWriteRequest request) {
        validateSectionRequest(versionId, null, request, false);
        ConfigurationVersion version = draftForUpdate(versionId);
        var definition = resolveDefinition(version, request.sectionDefinitionKey());
        if (sections.definitionExists(versionId, definition.getSectionKey(), null)) {
            throw conflict();
        }
        List<Rule> rules = resolveRules(version, definition, request.ruleIds());
        ConfigurationSection section = new ConfigurationSection();
        section.setConfigurationVersion(version);
        applySection(section, definition, request);
        sections.save(section);
        replaceLinks(section, rules, List.of());
        sections.flush();
        return new SectionWriteResult(section.getId(), section.getVersion());
    }

    public SectionWriteResult updateSection(Long versionId, Long sectionId, SectionWriteRequest request) {
        validateSectionRequest(versionId, sectionId, request, true);
        ConfigurationVersion version = draftForUpdate(versionId);
        ConfigurationSection section = sections.find(sectionId)
                .orElseThrow(() -> new NotFoundException("Section not found"));
        if (!Objects.equals(section.getConfigurationVersion().getId(), versionId)) {
            throw new NotFoundException("Section not found in version");
        }
        checkOrganization(version.getConfigurationSet(), section.getSectionDefinition().getOrganization());
        if (section.getVersion() != request.recordVersion()) {
            throw conflict();
        }
        var definition = resolveDefinition(version, request.sectionDefinitionKey());
        if (sections.definitionExists(versionId, definition.getSectionKey(), sectionId)) {
            throw conflict();
        }
        List<Rule> rules = resolveRules(version, definition, request.ruleIds());
        List<ConfigSectionRule> existing = links.findBySection(sectionId);
        applySection(section, definition, request);
        replaceLinks(section, rules, existing);
        try {
            sections.flush();
            if (section.getVersion() == request.recordVersion()
                    && !sections.incrementVersion(section, request.recordVersion())) {
                throw conflict();
            }
        } catch (OptimisticLockException ex) {
            throw conflict();
        }
        return new SectionWriteResult(section.getId(), section.getVersion());
    }

    public RuleWriteResult createRule(Long versionId, RuleWriteRequest request) {
        return createRule(versionId, request, null);
    }

    public RuleWriteResult createRule(Long versionId, RuleWriteRequest request, RuleExecutionSettings settings) {
        validateRuleRequest(versionId, null, request, false);
        ConfigurationVersion version = draftForUpdate(versionId);
        Rule rule = new Rule();
        rule.setRuleKey(request.ruleKey());
        applyRule(rule, version.getConfigurationSet(), request);
        applyExecutionSettings(rule, settings);
        ruleDao.save(rule);
        ruleDao.flush();
        return new RuleWriteResult(rule.getId(), rule.getVersion());
    }

    public RuleWriteResult updateRule(Long versionId, Long ruleId, RuleWriteRequest request) {
        return updateRule(versionId, ruleId, request, null);
    }

    public RuleWriteResult updateRule(Long versionId, Long ruleId, RuleWriteRequest request, RuleExecutionSettings settings) {
        validateRuleRequest(versionId, ruleId, request, true);
        ConfigurationVersion version = draftForUpdate(versionId);
        Rule original = ruleDao.find(ruleId).orElseThrow(() -> new NotFoundException("Rule not found"));
        List<ConfigSectionRule> existing = ruleDao.findLinksInVersion(versionId, ruleId);
        if (existing.isEmpty()) {
            throw new NotFoundException("Rule not referenced in version");
        }
        authorization.authorizeRuleOwner(original.getOrganization());
        checkOrganization(version.getConfigurationSet(), original.getOrganization());
        if (!original.isGlobal() && (original.getDeviceFamily() == null
                || version.getConfigurationSet().getDeviceType().getDeviceFamily() == null
                || !Objects.equals(original.getDeviceFamily().getId(),
                        version.getConfigurationSet().getDeviceType().getDeviceFamily().getId()))) {
            throw new BadRequestException("Rule is not applicable to this device family");
        }
        if (original.getVersion() != request.recordVersion()) {
            throw conflict();
        }
        if (request.ruleKey() != null && !Objects.equals(original.getRuleKey(), request.ruleKey())) {
            throw new BadRequestException("Rule key cannot be changed");
        }
        Rule copy = new Rule();
        copy.setRuleKey(original.getRuleKey());
        copy.setLockJobOnUnacceptableOutcome(original.isLockJobOnUnacceptableOutcome());
        copy.setFixable(original.getFixable());
        copy.setCorrectiveAction(original.getCorrectiveAction());
        copy.setPhotoRequired(original.getPhotoRequired());
        applyRule(copy, version.getConfigurationSet(), request);
        if (original.getUnacceptableResponseOverride() != null
                && (settings == null || (!settings.resetUnacceptableResponseOverride()
                && settings.unacceptableResponseOverride() == null))) {
            setOverride(copy, original.getUnacceptableResponseOverride());
        }
        applyExecutionSettings(copy, settings);
        for (ConfigSectionRule link : existing) {
            checkOrganization(version.getConfigurationSet(), link.getConfigurationSection().getSectionDefinition().getOrganization());
            if (link.getConfigurationSection().getSectionDefinition().getRuleType() != copy.getRuleType()) {
                throw new BadRequestException("Rule is not applicable to this section");
            }
        }
        ruleDao.save(copy);
        try {
            for (ConfigSectionRule old : existing) {
                ConfigurationSection section = old.getConfigurationSection();
                int expectedVersion = section.getVersion();
                ConfigSectionRule replacement = new ConfigSectionRule();
                replacement.setId(new ConfigSectionRuleId(section.getId(), copy.getId()));
                replacement.setConfigurationSection(section);
                replacement.setRule(copy);
                replacement.setSortOrder(old.getSortOrder());
                links.remove(old);
                links.save(replacement);
                if (!sections.incrementVersion(section, expectedVersion)) {
                    throw conflict();
                }
            }
            ruleDao.flush();
        } catch (OptimisticLockException ex) {
            throw conflict();
        }
        return new RuleWriteResult(copy.getId(), copy.getVersion());
    }

    private void applyExecutionSettings(Rule rule, RuleExecutionSettings settings) {
        if (settings == null) {
            return;
        }
        if (settings.lockJobOnUnacceptableOutcome() != null) rule.setLockJobOnUnacceptableOutcome(settings.lockJobOnUnacceptableOutcome());
        if (settings.fixable() != null) rule.setFixable(settings.fixable());
        if (settings.correctiveAction() != null) rule.setCorrectiveAction(settings.correctiveAction());
        if (settings.photoRequired() != null) rule.setPhotoRequired(settings.photoRequired());
        if (settings.resetUnacceptableResponseOverride() && settings.unacceptableResponseOverride() != null) {
            throw new BadRequestException("Cannot reset and set the override together");
        }
        if (settings.resetUnacceptableResponseOverride()) {
            rule.setAllowedUnacceptableResponses(null);
        } else if (settings.unacceptableResponseOverride() != null) {
            var responses = settings.unacceptableResponseOverride();
            if (responses.isEmpty() || responses.stream().anyMatch(Objects::isNull)
                    || new HashSet<>(responses).size() != responses.size()) {
                throw new BadRequestException("Invalid unacceptable response override");
            }
            setOverride(rule, new HashSet<>(responses));
        }
    }

    private void setOverride(Rule rule, Set<UnacceptableOutcomeType> responses) {
        if (responses.isEmpty() || !Arrays.asList(rule.getUnacceptableOutcomeOptions()).containsAll(responses)) {
            throw new BadRequestException("Override contains responses not allowed for this rule type");
        }
        rule.setAllowedUnacceptableResponses(responses);
    }

    private void validateRuleRequest(Long versionId, Long ruleId, RuleWriteRequest request, boolean update) {
        if (versionId == null || versionId <= 0 || (update && (ruleId == null || ruleId <= 0))
                || request == null || (!update && (request.ruleKey() == null || request.ruleKey().isBlank()))
                || request.ruleType() == null || request.displayName() == null || request.displayName().isBlank()
                || request.global() == null || (update && (request.recordVersion() == null || request.recordVersion() < 0))
                || (request.deviceFamilyId() != null && request.deviceFamilyId() <= 0)) {
            throw new BadRequestException("Invalid rule request");
        }
    }

    private void applyRule(Rule rule, ConfigurationSet set, RuleWriteRequest request) {
        DeviceFamily family = null;
        if (request.deviceFamilyId() != null) {
            family = deviceFamilies.find(request.deviceFamilyId())
                    .orElseThrow(() -> new NotFoundException("Device family not found"));
        }
        if (!request.global() && (family == null || set.getDeviceType().getDeviceFamily() == null
                || !Objects.equals(family.getId(), set.getDeviceType().getDeviceFamily().getId()))) {
            throw new BadRequestException("Rule is not applicable to this device family");
        }
        if (request.global() && family != null) {
            throw new BadRequestException("Global rule cannot specify a device family");
        }
        rule.setRuleType(request.ruleType());
        rule.setDisplayName(request.displayName());
        rule.setDescription(request.description());
        rule.setGlobal(request.global());
        rule.setDeviceFamily(family);
        rule.setOrganization(set.getOrganization());
    }

    private void validateSectionRequest(Long versionId, Long sectionId, SectionWriteRequest request, boolean update) {
        if (versionId == null || versionId <= 0 || (update && (sectionId == null || sectionId <= 0))
                || request == null || request.sectionDefinitionKey() == null || request.sectionDefinitionKey().isBlank()
                || request.overrideMode() == null || request.required() == null || request.sortOrder() == null
                || request.ruleIds() == null || (update && (request.recordVersion() == null || request.recordVersion() < 0))) {
            throw new BadRequestException("Invalid section request");
        }
        var unique = new HashSet<Long>();
        for (Long id : request.ruleIds()) {
            if (id == null || id <= 0 || !unique.add(id)) {
                throw new BadRequestException("Invalid or duplicate rule ID");
            }
        }
    }

    private ConfigurationVersion draftForUpdate(Long versionId) {
        ConfigurationVersion version = versions.findForUpdate(versionId)
                .orElseThrow(() -> new NotFoundException("Version not found"));
        ConfigurationSet set = version.getConfigurationSet();
        authorization.authorize(set.getScopeType(), set.getOrganization() == null ? null : set.getOrganization().getId());
        if (set.getScopeType() == ConfigSetScopeType.SITE || version.getStatus() != ConfigVersionStateType.DRAFT) {
            throw conflict();
        }
        return version;
    }

    private ConfigSectionDefinition resolveDefinition(ConfigurationVersion version, String key) {
        ConfigSectionDefinition definition = definitions.find(key)
                .orElseThrow(() -> new NotFoundException("Section definition not found"));
        checkOrganization(version.getConfigurationSet(), definition.getOrganization());
        return definition;
    }

    private List<Rule> resolveRules(ConfigurationVersion version, ConfigSectionDefinition definition, List<Long> ids) {
        List<Rule> rules = new ArrayList<>();
        ConfigurationSet set = version.getConfigurationSet();
        for (Long id : ids) {
            Rule rule = ruleDao.find(id).orElseThrow(() -> new NotFoundException("Rule not found"));
            checkOrganization(set, rule.getOrganization());
            if (rule.getRuleType() != definition.getRuleType()
                    || (!rule.isGlobal() && (rule.getDeviceFamily() == null
                    || set.getDeviceType().getDeviceFamily() == null
                    || !Objects.equals(rule.getDeviceFamily().getId(), set.getDeviceType().getDeviceFamily().getId())))) {
                throw new BadRequestException("Rule is not applicable to this section");
            }
            rules.add(rule);
        }
        return rules;
    }

    private void checkOrganization(ConfigurationSet set, Organization owner) {
        if (owner != null && (set.getScopeType() != ConfigSetScopeType.ORGANIZATION
                || set.getOrganization() == null || !Objects.equals(owner.getId(), set.getOrganization().getId()))) {
            throw new BadRequestException("Reference belongs to another organization");
        }
    }

    private void applySection(ConfigurationSection section, ConfigSectionDefinition definition, SectionWriteRequest request) {
        section.setSectionDefinition(definition);
        section.setOverrideMode(request.overrideMode());
        section.setRequired(request.required());
        section.setSortOrder(request.sortOrder());
    }

    private void replaceLinks(ConfigurationSection section, List<Rule> rules, List<ConfigSectionRule> existing) {
        var remaining = new HashMap<Long, ConfigSectionRule>();
        for (ConfigSectionRule link : existing) {
            remaining.put(link.getRule().getId(), link);
        }
        for (int i = 0; i < rules.size(); i++) {
            Rule rule = rules.get(i);
            ConfigSectionRule link = remaining.remove(rule.getId());
            if (link == null) {
                link = new ConfigSectionRule();
                link.setId(new ConfigSectionRuleId(section.getId(), rule.getId()));
                link.setConfigurationSection(section);
                link.setRule(rule);
                links.save(link);
            }
            link.setSortOrder(i);
        }
        remaining.values().forEach(links::remove);
    }


    private ClientErrorException conflict() {
        return new ClientErrorException("Configuration set conflict", Response.Status.CONFLICT);
    }

    private ConfigurationSetWriteResult result(ConfigurationSet set) {
        return new ConfigurationSetWriteResult(set.getId(), set.getDisplayName(), set.getVersion());
    }
}