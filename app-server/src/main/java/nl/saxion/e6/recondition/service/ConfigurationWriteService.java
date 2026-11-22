package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import jakarta.security.enterprise.SecurityContext;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.ConfigSectionRuleId;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.ConfigurationSection;
import nl.saxion.e6.recondition.domain.ConfigurationSet;
import nl.saxion.e6.recondition.domain.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.domain.DeviceFamily;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.Rule;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.mapping.ConfigurationSetWriteResult;
import nl.saxion.e6.recondition.mapping.DraftVersionWriteResult;
import nl.saxion.e6.recondition.mapping.SectionWriteRequest;
import nl.saxion.e6.recondition.mapping.SectionWriteResult;
import nl.saxion.e6.recondition.mapping.RuleWriteRequest;
import nl.saxion.e6.recondition.mapping.RuleWriteResult;
import nl.saxion.e6.recondition.repository.ConfigSectionRuleDao;
import nl.saxion.e6.recondition.repository.ConfigurationSectionDao;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.RuleDao;
import nl.saxion.e6.recondition.security.KeycloakJwtUserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;

import java.util.Objects;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

@ApplicationScoped
@Transactional
public class ConfigurationWriteService {
    @Inject
    private EntityManager em;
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
    private SecurityIdentity identity;
    @Inject
    private SecurityContext securityContext;
    @Inject
    private KeycloakJwtUserMapper tokenMapper;

    public ConfigurationSetWriteResult createConfigurationSet(
            Long deviceTypeId, Long organizationId, ConfigSetScopeType scope, String name) {
        if (deviceTypeId == null || deviceTypeId <= 0 || name == null || name.isBlank()
                || scope == null || scope == ConfigSetScopeType.SITE
                || (scope == ConfigSetScopeType.GLOBAL && organizationId != null)
                || (scope == ConfigSetScopeType.ORGANIZATION && (organizationId == null || organizationId <= 0))) {
            throw new BadRequestException("Invalid configuration set");
        }
        authorize(scope, organizationId);
        DeviceType device = em.find(DeviceType.class, deviceTypeId, LockModeType.PESSIMISTIC_WRITE);
        if (device == null) {
            throw new NotFoundException("Device type not found");
        }
        Organization organization = organizationId == null ? null : em.find(Organization.class, organizationId);
        if (organizationId != null && organization == null) {
            throw new NotFoundException("Organization not found");
        }
        String organizationCondition = organizationId == null
                ? "s.organization is null" : "s.organization.id = :organization";
        var query = em.createQuery("select count(s) from ConfigurationSet s where s.deviceType.id = :device and s.scopeType = :scope and " + organizationCondition, Long.class)
                .setParameter("device", deviceTypeId).setParameter("scope", scope);
        if (organizationId != null) {
            query.setParameter("organization", organizationId);
        }
        Long count = query.getSingleResult();
        if (count > 0) {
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
        authorize(set.getScopeType(), set.getOrganization() == null ? null : set.getOrganization().getId());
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
        ConfigurationSet set = em.find(ConfigurationSet.class, setId, LockModeType.PESSIMISTIC_WRITE);
        if (set == null) {
            throw new NotFoundException("Configuration set not found");
        }
        authorize(set.getScopeType(), set.getOrganization() == null ? null : set.getOrganization().getId());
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
                ConfigurationSection copy = new ConfigurationSection();
                copy.setConfigurationVersion(draft);
                copy.setSectionDefinition(original.getSectionDefinition());
                copy.setOverrideMode(original.getOverrideMode());
                copy.setRequired(original.getRequired());
                copy.setSortOrder(original.getSortOrder());
                em.persist(copy);
                for (ConfigSectionRule originalLink : original.getRules()) {
                    ConfigSectionRule link = new ConfigSectionRule();
                    link.setConfigurationSection(copy);
                    link.setRule(originalLink.getRule());
                    link.setSortOrder(originalLink.getSortOrder());
                    link.setId(new ConfigSectionRuleId(copy.getId(), originalLink.getRule().getId()));
                    em.persist(link);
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
        validateRuleRequest(versionId, null, request, false);
        ConfigurationVersion version = draftForUpdate(versionId);
        Rule rule = new Rule();
        rule.setRuleKey(request.ruleKey());
        applyRule(rule, version.getConfigurationSet(), request);
        ruleDao.save(rule);
        ruleDao.flush();
        return new RuleWriteResult(rule.getId(), rule.getVersion());
    }

    public RuleWriteResult updateRule(Long versionId, Long ruleId, RuleWriteRequest request) {
        validateRuleRequest(versionId, ruleId, request, true);
        ConfigurationVersion version = draftForUpdate(versionId);
        Rule original = ruleDao.find(ruleId).orElseThrow(() -> new NotFoundException("Rule not found"));
        List<ConfigSectionRule> existing = ruleDao.findLinksInVersion(versionId, ruleId);
        if (existing.isEmpty()) {
            throw new NotFoundException("Rule not referenced in version");
        }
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
        applyRule(copy, version.getConfigurationSet(), request);
        for (ConfigSectionRule link : existing) {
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
            family = em.find(DeviceFamily.class, request.deviceFamilyId());
            if (family == null) {
                throw new NotFoundException("Device family not found");
            }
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
        rule.setSchemaVersion(request.schemaVersion());
        rule.setGlobal(request.global());
        rule.setDeviceFamily(family);
        rule.setOrganization(set.getOrganization());
        try {
            rule.setMetadata(request.metadata() == null ? null : new ObjectMapper().convertValue(
                    request.metadata(), new TypeReference<java.util.Map<String, Object>>() {}));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid rule metadata", ex);
        }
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
        authorize(set.getScopeType(), set.getOrganization() == null ? null : set.getOrganization().getId());
        if (set.getScopeType() == ConfigSetScopeType.SITE || version.getStatus() != ConfigVersionStateType.DRAFT) {
            throw conflict();
        }
        return version;
    }

    private ConfigSectionDefinition resolveDefinition(ConfigurationVersion version, String key) {
        ConfigSectionDefinition definition = em.find(ConfigSectionDefinition.class, key);
        if (definition == null) {
            throw new NotFoundException("Section definition not found");
        }
        checkOrganization(version.getConfigurationSet(), definition.getOrganization());
        return definition;
    }

    private List<Rule> resolveRules(ConfigurationVersion version, ConfigSectionDefinition definition, List<Long> ids) {
        List<Rule> rules = new ArrayList<>();
        ConfigurationSet set = version.getConfigurationSet();
        for (Long id : ids) {
            Rule rule = em.find(Rule.class, id);
            if (rule == null) {
                throw new NotFoundException("Rule not found");
            }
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

    private void authorize(ConfigSetScopeType scope, Long organizationId) {
        if (identity.isAnonymous() || identity.getRealUser() == null
                || identity.getRealUser().getStatus() != UserStatusType.ACTIVE) {
            throw new ForbiddenException();
        }
        if (securityContext.isCallerInRole("ADMINISTRATOR")) {
            return;
        }
        var user = identity.getRealUser();
        var tokenOrganization = tokenMapper.extractOrganization(identity.getToken());
        if (scope == ConfigSetScopeType.ORGANIZATION && user.getOrganization() != null
                && tokenOrganization != null && tokenOrganization.getManagedId() != null
                && Objects.equals(tokenOrganization.getManagedId(), user.getOrganization().getManagedId())
                && Objects.equals(organizationId, user.getOrganization().getId())
                && (tokenMapper.extractRealmRoles(identity.getToken()).stream()
                .anyMatch(role -> "SUPERVISOR".equalsIgnoreCase(role))
                || tokenMapper.extractResourceRoles(identity.getToken()).stream()
                .anyMatch(role -> "SUPERVISOR".equalsIgnoreCase(role)))) {
            return;
        }
        throw new ForbiddenException();
    }

    private ClientErrorException conflict() {
        return new ClientErrorException("Configuration set conflict", Response.Status.CONFLICT);
    }

    private ConfigurationSetWriteResult result(ConfigurationSet set) {
        return new ConfigurationSetWriteResult(set.getId(), set.getDisplayName(), set.getVersion());
    }
}