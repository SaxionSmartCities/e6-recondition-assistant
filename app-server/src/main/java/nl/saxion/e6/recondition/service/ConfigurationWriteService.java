package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;
import java.math.BigDecimal;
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
import nl.saxion.e6.recondition.repository.RiskCharacteristicDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.DeviceFamilyDao;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristic;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;

import java.util.Objects;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@ApplicationScoped
@Transactional
public class ConfigurationWriteService {
    public record RuleExecutionSettings(Boolean fixable, String correctiveAction, Boolean photoRequired) {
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
    private RiskCharacteristicDao riskCharacteristics;
    @Inject
    private ConfigurationAuthorization authorization;
    @Inject
    private PublicationImpactService publicationImpact;

    public ConfigurationSetWriteResult createConfigurationSet(
            Long deviceTypeId, Long organizationId, ConfigSetScopeType scope, String name) {
        return createConfigurationSet(deviceTypeId, null, organizationId, scope, name);
    }

    public ConfigurationSetWriteResult createConfigurationSet(
            Long deviceTypeId, Long familyId, Long organizationId, ConfigSetScopeType scope, String name) {
        if ((deviceTypeId == null) == (familyId == null)
                || (deviceTypeId != null && deviceTypeId <= 0) || (familyId != null && familyId <= 0)
                || name == null || name.isBlank()
                || scope == null || scope == ConfigSetScopeType.SITE
                || (scope == ConfigSetScopeType.GLOBAL && organizationId != null)
                || (scope == ConfigSetScopeType.ORGANIZATION && (organizationId == null || organizationId <= 0))) {
            throw new BadRequestException("Invalid configuration set");
        }
        authorization.authorize(scope, organizationId);
        DeviceType device = deviceTypeId == null ? null : deviceTypes.findForUpdate(deviceTypeId)
                .orElseThrow(() -> new NotFoundException("Device type not found"));
        DeviceFamily family = familyId == null ? null : deviceFamilies.findForUpdate(familyId)
                .orElseThrow(() -> new NotFoundException("Device family not found"));
        Organization organization = organizationId == null ? null : organizations.find(organizationId)
                .orElseThrow(() -> new NotFoundException("Organization not found"));
        if ((device != null && sets.exists(deviceTypeId, organizationId, scope))
                || (family != null && sets.familyExists(familyId, organizationId, scope))) {
            throw conflict();
        }
        ConfigurationSet set = new ConfigurationSet();
        set.setDeviceType(device);
        set.setDeviceFamily(family);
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
        versions.lockPublicationGate();
        ConfigurationSet set = sets.findForUpdate(id).orElseThrow(() -> new NotFoundException("Configuration set not found"));
        authorization.authorize(set.getScopeType(), set.getOrganization() == null ? null : set.getOrganization().getId());
        if (versions.hasPublishedHistory(id)) throw conflict();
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

    public void publish(Long setId, Long versionId, int recordVersion) {
        throw new BadRequestException("Publication report required");
    }

    public void publish(Long setId, Long versionId, int recordVersion, String fingerprint, boolean confirmGaps) {
        if (setId == null || setId <= 0 || versionId == null || versionId <= 0 || recordVersion < 0
                || fingerprint == null || fingerprint.isBlank()) {
            throw new BadRequestException("Invalid publication request");
        }
        versions.lockPublicationGate();
        ConfigurationVersion candidate = versions.findForUpdate(versionId)
                .orElseThrow(() -> new NotFoundException("Version not found"));
        ConfigurationSet set = candidate.getConfigurationSet();
        authorization.authorize(set.getScopeType(), set.getOrganization() == null ? null : set.getOrganization().getId());
        if (!Objects.equals(set.getId(), setId) || candidate.getStatus() != ConfigVersionStateType.DRAFT
                || candidate.getVersion() != recordVersion) {
            throw new PublicationConflictException(PublicationConflictException.Code.STALE_REPORT, "Candidate changed", List.of());
        }
        var report = publicationImpact.calculate(versionId);
        if (!report.fingerprint().equals(fingerprint)) {
            throw new PublicationConflictException(PublicationConflictException.Code.STALE_REPORT, "Publication review changed", List.of());
        }
        if (!report.conflicts().isEmpty()) {
            throw new PublicationConflictException(PublicationConflictException.Code.AMBIGUOUS_ASSIGNMENTS, "Ambiguous assignments", report.conflicts());
        }
        if (!report.newlyUnavailable().isEmpty() && !confirmGaps) {
            throw new PublicationConflictException(PublicationConflictException.Code.GAP_CONFIRMATION_REQUIRED, "Confirmation required", List.of());
        }
        var previous = versions.publishedBySet(setId);
        if (previous.size() > 1) throw new IllegalStateException("Multiple published versions in configuration set");
        previous.forEach(version -> version.setStatus(ConfigVersionStateType.RETIRED));
        versions.flush();
        candidate.setStatus(ConfigVersionStateType.PUBLISHED);
        candidate.setPublishedAt(java.time.Instant.now());
        versions.flush();
    }

    public DraftVersionWriteResult createDraft(Long setId, Long sourceVersionId) {
        return createDraft(setId, sourceVersionId, null);
    }

    public DraftVersionWriteResult updateVersionSettings(
            Long id, int revision, Boolean familyOnlyStart, Boolean typeUsesFamily) {
        if (id == null || id <= 0 || revision < 0 || (familyOnlyStart == null) == (typeUsesFamily == null)) {
            throw new BadRequestException("Invalid version settings");
        }
        ConfigurationVersion version = draftForUpdate(id);
        if (version.getVersion() != revision) throw conflict();
        ConfigurationSet set = version.getConfigurationSet();
        if (set.getDeviceFamily() != null && set.getDeviceType() == null && familyOnlyStart != null) {
            version.setFamilyOnlyStart(familyOnlyStart);
        } else if (set.getDeviceType() != null && set.getDeviceFamily() == null && typeUsesFamily != null) {
            version.setTypeUsesFamily(typeUsesFamily);
        } else {
            throw new BadRequestException("Setting does not match configuration target");
        }
        try {
            versions.flush();
        } catch (OptimisticLockException ex) {
            throw conflict();
        }
        return new DraftVersionWriteResult(version.getId(), version.getVersionNumber(), version.getVersion());
    }

    public DraftVersionWriteResult createDraft(Long setId, Long sourceVersionId, Map<String, String> instructions) {
        if (instructions != null && instructions.entrySet().stream().anyMatch(entry ->
                entry.getKey() == null
                        || !Set.of("ON_HOLD", "ESCALATED", "IN_REPAIR", "COMPLETED", "SCRAPPED").contains(entry.getKey())
                        || entry.getValue() == null)) {
            throw new BadRequestException("Invalid status instructions");
        }
        if (setId == null || setId <= 0 || (sourceVersionId != null && sourceVersionId <= 0)) {
            throw new BadRequestException("Invalid draft request");
        }
        versions.lockPublicationGate();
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
        draft.setSchemaVersion(source == null ? "1.0.0" : source.getSchemaVersion());
        draft.setStatus(ConfigVersionStateType.DRAFT);
        if (source != null) {
            draft.setFamilyOnlyStart(source.getFamilyOnlyStart());
            draft.setTypeUsesFamily(source.getTypeUsesFamily());
            draft.setIntakePhotoRequired(source.getIntakePhotoRequired());
            draft.setFinalPhotoRequired(source.getFinalPhotoRequired());
        }
        var metadata = source == null || source.getMetadata() == null
                ? new HashMap<String, Object>() : new HashMap<>(source.getMetadata());
        if (instructions != null) {
            metadata.put("statusInstructions", new HashMap<>(instructions));
        }
        draft.setMetadata(metadata);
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
                copy.setScoreLowerCutoff(original.getScoreLowerCutoff());
                copy.setScoreUpperCutoff(original.getScoreUpperCutoff());
                copy.setScrapOnAllScoredRulesFail(original.getScrapOnAllScoredRulesFail());
                sections.save(copy);
                for (ConfigSectionRule originalLink : original.getRules()) {
                    ConfigSectionRule link = new ConfigSectionRule();
                    link.setConfigurationSection(copy);
                    link.setRule(originalLink.getRule());
                    link.setSortOrder(originalLink.getSortOrder());
                    link.setScoreWeight(originalLink.getScoreWeight());
                    link.setId(new ConfigSectionRuleId(copy.getId(), originalLink.getRule().getId()));
                    links.save(link);
                }
            }
        }
        versions.flush();
        return new DraftVersionWriteResult(draft.getId(), draft.getVersionNumber());
    }

    public void deleteDraft(Long versionId) {
        deleteDraft(null, versionId);
    }

    public void deleteDraft(Long setId, Long versionId) {
        if (versionId == null || versionId <= 0 || (setId != null && setId <= 0)) {
            throw new BadRequestException("Invalid version ID");
        }
        ConfigurationVersion version = draftForUpdate(versionId);
        if (setId != null && !Objects.equals(version.getConfigurationSet().getId(), setId)) {
            throw new BadRequestException("Version does not belong to configuration set");
        }
        ConfigurationSet configurationSet = version.getConfigurationSet();
        Long configurationSetId = configurationSet != null ? configurationSet.getId() : null;
        for (ConfigurationSection section : sections.findByVersion(version.getId())) {
            for (ConfigSectionRule link : links.findBySection(section.getId())) {
                links.remove(link);
            }
            sections.remove(section);
        }
        versions.deleteDraftDependencies(version.getId());
        versions.remove(version);
        versions.flush();
        if (configurationSetId != null && versions.countBySet(configurationSetId) == 0) {
            sets.remove(configurationSet);
            sets.flush();
        }
    }

    public int cleanupEmptySets() {
        return sets.cleanupEmptySets();
    }

    public SectionWriteResult createSection(Long versionId, SectionWriteRequest request) {
        validateSectionRequest(versionId, null, request, false);
        ConfigurationVersion version = draftForUpdate(versionId);
        var definition = resolveDefinition(version, request.sectionDefinitionKey());
        if (sections.definitionExists(versionId, definition.getSectionKey(), null)) {
            throw conflict();
        }
        List<Rule> rules = resolveRules(version, definition, sectionRuleIds(request));
        ConfigurationSection section = new ConfigurationSection();
        section.setConfigurationVersion(version);
        applySection(section, definition, request);
        sections.save(section);
        replaceLinks(section, rules, List.of(), request);
        sections.flush();
        versions.incrementRevision(version);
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
        List<Rule> rules = resolveRules(version, definition, sectionRuleIds(request));
        List<ConfigSectionRule> existing = links.findBySection(sectionId);
        applySection(section, definition, request);
        replaceLinks(section, rules, existing, request);
        try {
            sections.flush();
            if (section.getVersion() == request.recordVersion()
                    && !sections.incrementVersion(section, request.recordVersion())) {
                throw conflict();
            }
        } catch (OptimisticLockException ex) {
            throw conflict();
        }
        versions.incrementRevision(version);
        return new SectionWriteResult(section.getId(), section.getVersion());
    }

    public void deleteSection(Long versionId, Long sectionId) {
        if (versionId == null || versionId <= 0 || sectionId == null || sectionId <= 0) {
            throw new BadRequestException("Invalid version or section ID");
        }
        ConfigurationVersion version = draftForUpdate(versionId);
        ConfigurationSection section = sections.find(sectionId)
                .orElseThrow(() -> new NotFoundException("Section not found"));
        if (!Objects.equals(section.getConfigurationVersion().getId(), versionId)) {
            throw new NotFoundException("Section not found in version");
        }
        checkOrganization(version.getConfigurationSet(), section.getSectionDefinition().getOrganization());
        for (ConfigSectionRule link : links.findBySection(sectionId)) {
            links.remove(link);
        }
        sections.remove(section);
        sections.flush();
        versions.incrementRevision(version);
    }

    public RuleWriteResult createRule(Long versionId, RuleWriteRequest request) {
        return createRule(versionId, request, null);
    }

    public RuleWriteResult createRule(Long versionId, RuleWriteRequest request, RuleExecutionSettings settings) {
        validateRuleRequest(versionId, null, request, false);
        validateRuleAttributes(request, settings, null);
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
        validateRuleAttributes(request, settings, original);
        List<ConfigSectionRule> existing = ruleDao.findLinksInVersion(versionId, ruleId);
        if (existing.isEmpty()) {
            throw new NotFoundException("Rule not referenced in version");
        }
        authorization.authorizeRuleOwner(original.getOrganization());
        checkOrganization(version.getConfigurationSet(), original.getOrganization());
        if (original.getDeviceFamily() != null && (targetFamily(version.getConfigurationSet()) == null
                || !Objects.equals(original.getDeviceFamily().getId(),
                        targetFamily(version.getConfigurationSet()).getId()))) {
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
        if (original.getRuleType() == RuleType.SAFETY_GATE) {
            copy.setHazardousAnswer(original.getHazardousAnswer());
            copy.setSafetyPriority(original.getSafetyPriority());
            copy.setScrapOnFailure(original.isScrapOnFailure());
            copy.setHandlingInstructions(original.getHandlingInstructions());
            copy.setRiskCharacteristic(original.getRiskCharacteristic());
        } else if (original.getRuleType() == RuleType.INSPECTION_POINT) {
            copy.setFixable(original.getFixable());
            copy.setCorrectiveAction(original.getCorrectiveAction());
            copy.setPhotoRequired(original.getPhotoRequired());
            copy.setHandlingInstructions(original.getHandlingInstructions());
        } else {
            copy.setHandlingInstructions(original.getHandlingInstructions());
        }
        applyRule(copy, version.getConfigurationSet(), request);
        applyExecutionSettings(copy, settings);
        for (ConfigSectionRule link : existing) {
            checkOrganization(version.getConfigurationSet(), link.getConfigurationSection().getSectionDefinition().getOrganization());
            if (link.getConfigurationSection().getSectionDefinition().getPhaseType() == null) {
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
                replacement.setScoreWeight(old.getScoreWeight());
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
        versions.incrementRevision(version);
        return new RuleWriteResult(copy.getId(), copy.getVersion());
    }

    public void deleteRule(Long ruleId) {
        if (ruleId == null || ruleId <= 0) {
            throw new BadRequestException("Invalid rule ID");
        }
        Rule rule = ruleDao.find(ruleId).orElseThrow(() -> new NotFoundException("Rule not found"));
        authorization.authorizeRuleOwner(rule.getOrganization());
        long activeUsages = ruleDao.countActiveUsages(ruleId);
        if (activeUsages > 0) {
            throw new ClientErrorException(Response.status(Response.Status.CONFLICT)
                    .entity("Rule is currently in use in an active or draft configuration version").build());
        }
        long totalUsages = ruleDao.countTotalUsages(ruleId);
        if (totalUsages > 0) {
            rule.setRetired(true);
            ruleDao.flush();
        } else {
            ruleDao.deleteRuleMedia(ruleId);
            ruleDao.remove(rule);
            ruleDao.flush();
        }
    }

    private void applyExecutionSettings(Rule rule, RuleExecutionSettings settings) {
        if (rule.getRuleType() == RuleType.SAFETY_GATE) {
            rule.setFixable(null);
            rule.setCorrectiveAction(null);
            rule.setPhotoRequired(false);
        } else if (rule.getRuleType() == RuleType.APPROVED_ACTION) {
            rule.setFixable(null);
            rule.setCorrectiveAction(null);
            rule.setPhotoRequired(false);
        }
        if (settings == null) {
            return;
        }
        if (rule.getRuleType() == RuleType.INSPECTION_POINT) {
            if (settings.fixable() != null) rule.setFixable(settings.fixable());
            if (settings.correctiveAction() != null) rule.setCorrectiveAction(settings.correctiveAction());
            if (settings.photoRequired() != null) rule.setPhotoRequired(settings.photoRequired());
        }
    }

    private void validateRuleAttributes(RuleWriteRequest request, RuleExecutionSettings settings, Rule original) {
        RuleType type = request.ruleType();
        if (type == RuleType.SAFETY_GATE) {
            WorkflowSnapshot.HazardousAnswer hazardous = request.hazardousAnswer() != null ? request.hazardousAnswer()
                    : (original != null && original.getRuleType() == RuleType.SAFETY_GATE ? original.getHazardousAnswer() : null);
            if (hazardous == null) {
                throw new BadRequestException("Hazardous answer is required for safety gates");
            }
            if (settings != null && (settings.fixable() != null || settings.correctiveAction() != null)) {
                throw new BadRequestException("Fixable and corrective action are not allowed for safety gates");
            }
            if (settings != null && Boolean.TRUE.equals(settings.photoRequired())) {
                throw new BadRequestException("Photo required is not allowed for safety gates");
            }
            if (request.riskCharacteristicId() != null && request.riskCharacteristicId() <= 0) {
                throw new BadRequestException("Invalid risk characteristic ID");
            }
            if (request.riskCharacteristicId() != null && Boolean.TRUE.equals(request.resetRiskCharacteristic())) {
                throw new BadRequestException("Cannot set and reset risk characteristic together");
            }
            if (original == null && Boolean.TRUE.equals(request.resetRiskCharacteristic())) {
                throw new BadRequestException("Cannot reset risk characteristic on create");
            }
        } else if (type == RuleType.INSPECTION_POINT) {
            if (request.hazardousAnswer() != null) {
                throw new BadRequestException("Hazardous answer is only allowed for safety gates");
            }
            if (request.safetyPriority() != null) {
                throw new BadRequestException("Safety priority is only allowed for safety gates");
            }
            if (Boolean.TRUE.equals(request.scrapOnFailure())) {
                throw new BadRequestException("Scrap on failure is only allowed for safety gates");
            }
            if (request.riskCharacteristicId() != null || Boolean.TRUE.equals(request.resetRiskCharacteristic())) {
                throw new BadRequestException("Risk characteristic is only allowed for safety gates");
            }
            Boolean fixable = (settings != null && settings.fixable() != null) ? settings.fixable()
                    : (original != null && original.getRuleType() == RuleType.INSPECTION_POINT ? original.getFixable() : null);
            String action = (settings != null && settings.correctiveAction() != null) ? settings.correctiveAction()
                    : (original != null && original.getRuleType() == RuleType.INSPECTION_POINT ? original.getCorrectiveAction() : null);
            if (action != null && (!Boolean.TRUE.equals(fixable) || action.isBlank())) {
                throw new BadRequestException("Corrective action requires fixable to be true");
            }
        } else if (type == RuleType.APPROVED_ACTION) {
            if (request.hazardousAnswer() != null) {
                throw new BadRequestException("Hazardous answer is only allowed for safety gates");
            }
            if (request.safetyPriority() != null) {
                throw new BadRequestException("Safety priority is only allowed for safety gates");
            }
            if (Boolean.TRUE.equals(request.scrapOnFailure())) {
                throw new BadRequestException("Scrap on failure is only allowed for safety gates");
            }
            if (request.riskCharacteristicId() != null || Boolean.TRUE.equals(request.resetRiskCharacteristic())) {
                throw new BadRequestException("Risk characteristic is only allowed for safety gates");
            }
            if (settings != null && (settings.fixable() != null || settings.correctiveAction() != null)) {
                throw new BadRequestException("Fixable and corrective action are not allowed for approved actions");
            }
            if (settings != null && Boolean.TRUE.equals(settings.photoRequired())) {
                throw new BadRequestException("Photo required is not allowed for approved actions");
            }
        }
    }

    private void validateRuleRequest(Long versionId, Long ruleId, RuleWriteRequest request, boolean update) {
        if (versionId == null || versionId <= 0 || (update && (ruleId == null || ruleId <= 0))
                || request == null || (!update && (request.ruleKey() == null || request.ruleKey().isBlank()))
                || request.ruleType() == null || request.displayName() == null || request.displayName().isBlank()
                || (update && (request.recordVersion() == null || request.recordVersion() < 0))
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
        if (family != null && (targetFamily(set) == null
                || !Objects.equals(family.getId(), targetFamily(set).getId()))) {
            throw new BadRequestException("Rule is not applicable to this device family");
        }
        rule.setRuleType(request.ruleType());
        rule.setDisplayName(request.displayName());
        rule.setPrompt(request.prompt());
        rule.setDeviceFamily(family);
        rule.setOrganization(set.getOrganization());
        if (request.ruleType() == RuleType.SAFETY_GATE) {
            if (request.hazardousAnswer() != null) rule.setHazardousAnswer(request.hazardousAnswer());
            if (request.safetyPriority() != null) rule.setSafetyPriority(request.safetyPriority());
            if (request.scrapOnFailure() != null) rule.setScrapOnFailure(request.scrapOnFailure());
            if (request.handlingInstructions() != null) rule.setHandlingInstructions(request.handlingInstructions());
            if (Boolean.TRUE.equals(request.resetRiskCharacteristic())) {
                rule.setRiskCharacteristic(null);
            } else if (request.riskCharacteristicId() != null) {
                RiskCharacteristic rc = riskCharacteristics.find(request.riskCharacteristicId())
                        .orElseThrow(() -> new NotFoundException("Risk characteristic not found"));
                rule.setRiskCharacteristic(rc);
            }
        } else {
            rule.setHazardousAnswer(null);
            rule.setSafetyPriority(null);
            rule.setScrapOnFailure(false);
            rule.setRiskCharacteristic(null);
            if (request.handlingInstructions() != null) rule.setHandlingInstructions(request.handlingInstructions());
        }
    }

    private void validateSectionRequest(Long versionId, Long sectionId, SectionWriteRequest request, boolean update) {
        if (versionId == null || versionId <= 0 || (update && (sectionId == null || sectionId <= 0))
                || request == null || request.sectionDefinitionKey() == null || request.sectionDefinitionKey().isBlank()
                || request.overrideMode() == null || request.required() == null || request.sortOrder() == null
                || (request.ruleIds() == null && request.ruleLinks() == null)
                || (request.ruleIds() != null && request.ruleLinks() != null)
                || (update && (request.recordVersion() == null || request.recordVersion() < 0))) {
            throw new BadRequestException("Invalid section request");
        }
        BigDecimal lower = request.scoreLowerCutoff();
        BigDecimal upper = request.scoreUpperCutoff();
        if ((Boolean.TRUE.equals(request.resetScoreCutoffs()) && (lower != null || upper != null))
                || (lower == null) != (upper == null) || (lower != null
                && (!validScore(lower) || !validScore(upper) || lower.compareTo(upper) > 0))) {
            throw new BadRequestException("Invalid section cutoffs");
        }
        if (request.ruleLinks() != null && request.ruleLinks().stream().anyMatch(link -> link == null
                || (link.scoreWeight() != null && !validScore(link.scoreWeight())))) {
            throw new BadRequestException("Invalid rule weight");
        }
        var unique = new HashSet<Long>();
        for (Long id : sectionRuleIds(request)) {
            if (id == null || id <= 0 || !unique.add(id)) {
                throw new BadRequestException("Invalid or duplicate rule ID");
            }
        }
    }

    private boolean validScore(BigDecimal score) {
        return score.signum() >= 0 && score.compareTo(BigDecimal.TEN) <= 0;
    }

    private List<Long> sectionRuleIds(SectionWriteRequest request) {
        return request.ruleLinks() == null ? request.ruleIds()
                : request.ruleLinks().stream().map(link -> link.ruleId()).toList();
    }

    private ConfigurationVersion draftForUpdate(Long versionId) {
        versions.lockPublicationGate();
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
            if (definition.getPhaseType() == null || rule.getRuleType() == null
                    || (rule.getDeviceFamily() != null && (targetFamily(set) == null
                    || !Objects.equals(rule.getDeviceFamily().getId(), targetFamily(set).getId())))) {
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

    private DeviceFamily targetFamily(ConfigurationSet set) {
        return set.getDeviceFamily() != null ? set.getDeviceFamily()
                : set.getDeviceType() == null ? null : set.getDeviceType().getDeviceFamily();
    }

    private void applySection(ConfigurationSection section, ConfigSectionDefinition definition, SectionWriteRequest request) {
        section.setSectionDefinition(definition);
        section.setOverrideMode(request.overrideMode());
        section.setRequired(request.required());
        section.setSortOrder(request.sortOrder());
        if (Boolean.TRUE.equals(request.resetScoreCutoffs())) {
            section.setScoreLowerCutoff(null);
            section.setScoreUpperCutoff(null);
        } else if (request.scoreLowerCutoff() != null) {
            section.setScoreLowerCutoff(request.scoreLowerCutoff());
            section.setScoreUpperCutoff(request.scoreUpperCutoff());
        }
        if (request.scrapOnAllScoredRulesFail() != null) {
            section.setScrapOnAllScoredRulesFail(request.scrapOnAllScoredRulesFail());
        }
    }

    private void replaceLinks(ConfigurationSection section, List<Rule> rules, List<ConfigSectionRule> existing, SectionWriteRequest request) {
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
            if (request.ruleLinks() != null) link.setScoreWeight(request.ruleLinks().get(i).scoreWeight());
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