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
import nl.saxion.e6.recondition.domain.ApplicabilityModeType;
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
import nl.saxion.e6.recondition.domain.entity.Rule;
import nl.saxion.e6.recondition.mapping.WorkflowConfigValidator;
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
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@ApplicationScoped
@Transactional
public class ConfigurationWriteService {
    @Inject
    private PublicationImpactService publicationImpact;
    public record RuleExecutionSettings(
            Boolean lockJobOnUnacceptableOutcome, Boolean fixable, String correctiveAction, PhotoRequiredType photoRequired,
            String lockedOutcomeMessage, boolean resetLockedOutcomeMessage, Boolean safetyRelated) {
        public RuleExecutionSettings(Boolean lockJobOnUnacceptableOutcome, Boolean fixable, String correctiveAction,
                PhotoRequiredType photoRequired, String lockedOutcomeMessage, boolean resetLockedOutcomeMessage) {
            this(lockJobOnUnacceptableOutcome, fixable, correctiveAction, photoRequired, lockedOutcomeMessage, resetLockedOutcomeMessage, null);
        }
        public RuleExecutionSettings(Boolean lockJobOnUnacceptableOutcome, Boolean fixable, String correctiveAction, PhotoRequiredType photoRequired) {
            this(lockJobOnUnacceptableOutcome, fixable, correctiveAction, photoRequired, null, false, null);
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
    @Inject
    private PublishedAssignmentValidator assignmentValidator;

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
        if (device != null && sets.exists(deviceTypeId, organizationId, scope)) {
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

    /** Revalidates a review under the publication gate before changing published state. */
    public void publish(Long setId, Long versionId, int recordVersion, String fingerprint, boolean confirmGaps) {
        if (setId == null || setId <= 0 || versionId == null || versionId <= 0 || recordVersion < 0
                || fingerprint == null || fingerprint.isBlank()) {
            throw new BadRequestException("Invalid publication request");
        }
        versions.lockPublicationGate();
        ConfigurationSet set = sets.findForUpdate(setId)
                .orElseThrow(() -> new NotFoundException("Configuration set not found"));
        authorization.authorize(set.getScopeType(), set.getOrganization() == null ? null : set.getOrganization().getId());
        ConfigurationVersion candidate = versions.findForUpdate(versionId)
                .orElseThrow(() -> new NotFoundException("Version not found"));
        if (!Objects.equals(setId, candidate.getConfigurationSet().getId())
                || candidate.getStatus() != ConfigVersionStateType.DRAFT || candidate.getVersion() != recordVersion) {
            throw new PublicationConflictException(PublicationConflictException.Code.STALE_REPORT, "Stale publication report", List.of());
        }
        var report = publicationImpact.calculate(versionId);
        if (!Objects.equals(report.candidateId(), versionId) || report.candidateRevision() != recordVersion
                || !report.fingerprint().equals(fingerprint)) {
            throw new PublicationConflictException(PublicationConflictException.Code.STALE_REPORT, "Stale publication report", List.of());
        }
        if (!report.conflicts().isEmpty()) throw new PublicationConflictException(PublicationConflictException.Code.AMBIGUOUS_ASSIGNMENTS, "Ambiguous assignments", report.conflicts());
        if (!confirmGaps && (!report.newlyUnavailable().isEmpty()
                || report.changes().stream().anyMatch(PublicationImpactService.LayerChange::lost))) {
            throw new PublicationConflictException(PublicationConflictException.Code.GAP_CONFIRMATION_REQUIRED, "Gap confirmation required", List.of());
        }
        try {
            WorkflowConfigValidator.validateOccurrenceAware(candidate);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid configuration version: " + ex.getMessage(), ex);
        }
        assignmentValidator.validateReplacement(candidate);
        for (ConfigurationVersion previous : versions.publishedBySet(setId)) {
            previous.setStatus(ConfigVersionStateType.RETIRED);
        }
        versions.flush();
        candidate.setStatus(ConfigVersionStateType.PUBLISHED);
        candidate.setPublishedAt(Instant.now());
        versions.flush();
    }

    public DraftVersionWriteResult createDraft(Long setId, Long sourceVersionId) {
        return createDraft(setId, sourceVersionId, null);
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
            draft.setApplicabilityMode(source.getApplicabilityMode());
            draft.getApplicabilityDeviceTypes().addAll(source.getApplicabilityDeviceTypes());
            draft.setIntakePhotoRequired(source.getIntakePhotoRequired());
            draft.setFinalPhotoRequired(source.getFinalPhotoRequired());
        } else if (set.getDeviceFamily() != null) {
            draft.setApplicabilityMode(ApplicabilityModeType.ALL_EXCEPT);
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
                || targetFamily(version.getConfigurationSet()) == null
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
        copy.setLockJobOnUnacceptableOutcome(original.isLockJobOnUnacceptableOutcome());
        copy.setSafetyRelated(original.isSafetyRelated());
        copy.setFixable(original.getFixable());
        copy.setCorrectiveAction(original.getCorrectiveAction());
        copy.setLockedOutcomeMessage(original.getLockedOutcomeMessage());
        copy.setPhotoRequired(original.getPhotoRequired());
        copy.setHazardousAnswer(original.getHazardousAnswer());
        copy.setSafetyPriority(original.getSafetyPriority());
        copy.setRiskCharacteristic(original.getRiskCharacteristic());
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

    private void applyExecutionSettings(Rule rule, RuleExecutionSettings settings) {
        if (settings == null) {
            return;
        }
        if (settings.lockJobOnUnacceptableOutcome() != null) rule.setLockJobOnUnacceptableOutcome(settings.lockJobOnUnacceptableOutcome());
        if (settings.safetyRelated() != null) rule.setSafetyRelated(settings.safetyRelated());
        if (settings.fixable() != null) rule.setFixable(settings.fixable());
        if (settings.correctiveAction() != null) rule.setCorrectiveAction(settings.correctiveAction());
        if (settings.resetLockedOutcomeMessage() && settings.lockedOutcomeMessage() != null) {
            throw new BadRequestException("Cannot reset and set the locked outcome message together");
        }
        if (settings.resetLockedOutcomeMessage()) rule.setLockedOutcomeMessage(null);
        else if (settings.lockedOutcomeMessage() != null) rule.setLockedOutcomeMessage(settings.lockedOutcomeMessage());
        if (settings.photoRequired() != null) rule.setPhotoRequired(settings.photoRequired());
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
        if (!request.global() && (family == null || targetFamily(set) == null
                || !Objects.equals(family.getId(), targetFamily(set).getId()))) {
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
        if (request.hazardousAnswer() != null) rule.setHazardousAnswer(request.hazardousAnswer());
        if (request.safetyPriority() != null) rule.setSafetyPriority(request.safetyPriority());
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

    public void updateApplicability(Long versionId, Integer recordVersion, ApplicabilityModeType mode, List<Long> ids) {
        if (versionId == null || versionId <= 0 || recordVersion == null || recordVersion < 0
                || mode == null || ids == null || ids.stream().anyMatch(id -> id == null || id <= 0)
                || new HashSet<>(ids).size() != ids.size()) {
            throw new BadRequestException("Invalid applicability");
        }
        ConfigurationVersion version = draftForUpdate(versionId);
        DeviceFamily family = version.getConfigurationSet().getDeviceFamily();
        if (family == null || version.getVersion() != recordVersion) throw conflict();
        Set<DeviceType> selected = new HashSet<>();
        for (Long id : ids) {
            DeviceType type = deviceTypes.find(id).orElseThrow(() -> new NotFoundException("Device type not found"));
            if (type.getDeviceFamily() == null || !Objects.equals(family.getId(), type.getDeviceFamily().getId())) {
                throw new BadRequestException("Device type does not belong to family");
            }
            selected.add(type);
        }
        version.setApplicabilityMode(mode);
        version.getApplicabilityDeviceTypes().clear();
        version.getApplicabilityDeviceTypes().addAll(selected);
        try {
            versions.incrementRevision(version);
            versions.flush();
        } catch (OptimisticLockException ex) {
            throw conflict();
        }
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
                    || (!rule.isGlobal() && (rule.getDeviceFamily() == null
                    || targetFamily(set) == null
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