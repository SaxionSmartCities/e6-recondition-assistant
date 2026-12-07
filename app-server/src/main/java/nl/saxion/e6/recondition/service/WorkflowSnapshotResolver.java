package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.entity.Audit;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;

/** Resolves and persists workflow snapshots. */
@ApplicationScoped
public class WorkflowSnapshotResolver {
  @Inject ConfigurationVersionDao versions;
  @Inject ObjectMapper objectMapper;
  @Inject ConfigurationPayloadDao payloads;
  static final String SNAPSHOT_SCHEMA = "workflow-snapshot/1";

  @Inject ConfigurationAuthorization authorization;

  @Transactional
  public ConfigurationPayload resolveAndPersist(DeviceType device, Organization organization)
      throws NotFoundException {
    return persist(resolve(device, organization));
  }

  ConfigurationPayload persist(WorkflowSnapshot snapshot) {
    try {
      String json = objectMapper.writer().with(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
          .writeValueAsString(snapshot);
      String checksum = Base64.getEncoder().encodeToString(
          MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8)));
      ConfigurationPayload stored = payloads.insertIfAbsent(json, SNAPSHOT_SCHEMA, checksum);
      if (!SNAPSHOT_SCHEMA.equals(stored.getSchemaVersion()) || !json.equals(stored.getPayload())
          || !checksum.equals(stored.getChecksum())) {
        throw new IllegalStateException("Workflow snapshot checksum collision or schema mismatch");
      }
      return stored;
    } catch (JsonProcessingException | NoSuchAlgorithmException e) {
      throw new IllegalStateException("Cannot serialize or hash workflow snapshot", e);
    }
  }

  /** Resolves without persisting; callers must authorize access to the organization. */
  @Transactional
  public WorkflowSnapshot resolve(DeviceType device, Organization organization) throws NotFoundException {
    Objects.requireNonNull(device, "device");
    Objects.requireNonNull(organization, "organization");
    versions.lockPublicationGate();
    return resolveSelection(select(versions.publishedForOrganization(device, organization)));
  }

  record Selection(List<ConfigurationVersion> families, List<ConfigurationVersion> types) {}

  static Selection select(List<ConfigurationVersion> candidates) {
    return new Selection(candidates.stream().filter(v -> v.getConfigurationSet().getDeviceType() == null).toList(),
        candidates.stream().filter(v -> v.getConfigurationSet().getDeviceType() != null).toList());
  }

  static Selection effectiveSelection(Selection selection) {
    if (selection.families().size() > 1 || selection.types().size() > 1) return selection;
    if (!selection.types().isEmpty() && !selection.types().getFirst().getTypeUsesFamily()) {
      return new Selection(List.of(), selection.types());
    }
    if (selection.types().isEmpty() && !selection.families().isEmpty()
        && !selection.families().getFirst().getFamilyOnlyStart()) {
      return new Selection(List.of(), selection.types());
    }
    return selection;
  }

  WorkflowSnapshot resolveSelection(Selection selection) throws NotFoundException {
    ConfigurationVersion family = null;
    ConfigurationVersion type = null;
    if (selection.families().size() > 1) throw new IllegalStateException("Multiple published family configurations");
    if (selection.types().size() > 1) throw new IllegalStateException("Multiple published type configurations");
    if (!selection.families().isEmpty()) family = selection.families().getFirst();
    if (!selection.types().isEmpty()) type = selection.types().getFirst();
    var effective = effectiveSelection(selection);
    family = effective.families().isEmpty() ? null : effective.families().getFirst();
    if (family == null && (type == null || type.getTypeUsesFamily())) {
      throw new NotFoundException("No usable published configuration for device type and organization");
    }
    return resolveFamilyType(family, type);
  }

  @Transactional
  public ConfigurationPayload previewAndPersist(DeviceType device, Organization organization) throws NotFoundException {
    return persist(preview(device, organization));
  }

  @Transactional
  public WorkflowSnapshot preview(DeviceType device, Organization organization) throws NotFoundException {
    Objects.requireNonNull(device, "device");
    Objects.requireNonNull(organization, "organization");
    var access = authorization.access();
    if (access.organizationId() == null || !Objects.equals(access.organizationId(), organization.getId())) {
      throw new jakarta.ws.rs.ForbiddenException();
    }
    versions.lockPublicationGate();
    var published = versions.publishedForOrganization(device, organization);
    var drafts = versions.findDrafts(device, organization, ConfigSetScopeType.ORGANIZATION);
    Map<Long, ConfigurationVersion> latestDrafts = new HashMap<>();
    for (var draft : drafts) {
      latestDrafts.merge(draft.getConfigurationSet().getId(), draft,
          (first, second) -> first.getVersionNumber() >= second.getVersionNumber() ? first : second);
    }
    var candidates = new ArrayList<ConfigurationVersion>();
    for (var version : published) {
      if (!latestDrafts.containsKey(version.getConfigurationSet().getId())) candidates.add(version);
    }
    candidates.addAll(latestDrafts.values());
    return resolveSelection(select(candidates));
  }

  WorkflowSnapshot resolveVersions(ConfigurationVersion global, ConfigurationVersion org) {
    return resolveVersions(global, org, false);
  }

  private WorkflowSnapshot resolveFamilyType(ConfigurationVersion family, ConfigurationVersion type) {
    return resolveVersions(family, type, true);
  }

  private WorkflowSnapshot resolveVersions(ConfigurationVersion global, ConfigurationVersion org,
      boolean familyType) {
    if (global == null && org == null) {
      throw new IllegalArgumentException("At least one configuration is required");
    }
    var sectionIds = new HashSet<Long>();
    if (global != null) {
      validateSource(global, sectionIds);
    }
    if (org != null) {
      validateSource(org, sectionIds);
    }
    WorkflowSnapshot.Source globalSource = global == null ? null : source(global);
    WorkflowSnapshot.Source orgSource = org == null ? null : source(org);
    List<ConfigurationSection> result = new ArrayList<>(global == null ? List.of() : ordered(global));
    if (org != null) {
      var overridden = new HashSet<String>();
      for (ConfigurationSection override : ordered(org)) {
        String key = key(override);
        List<ConfigurationSection> matches = (global == null ? List.<ConfigurationSection>of() : global.getConfigurationSections()).stream()
            .filter(section -> key(section).equals(key)).toList();
        if (matches.size() > 1 || (!matches.isEmpty() && !overridden.add(key))) {
          throw new IllegalArgumentException("Ambiguous organization section override: " + key);
        }
        int index = matches.isEmpty() ? -1 : result.indexOf(matches.getFirst());
        if (index < 0) {
          if (override.getOverrideMode() != OverrideModeType.REPLACE) {
            throw new IllegalArgumentException("Section without global base requires REPLACE: " + key);
          }
          result.add(override);
        } else {
          ConfigurationSection base = result.get(index);
          if (base.getOverrideMode() != OverrideModeType.LOCKED
              && override.getOverrideMode() == OverrideModeType.REPLACE) {
            result.set(index, override);
          } else if (base.getOverrideMode() != OverrideModeType.LOCKED
              && (override.getOverrideMode() == OverrideModeType.MERGE
                  || override.getOverrideMode() == OverrideModeType.APPEND)) {
            result.set(index, mergeRules(base, override));
          } else if (base.getOverrideMode() != OverrideModeType.LOCKED
              && override.getOverrideMode() != OverrideModeType.INHERIT
              && override.getOverrideMode() != OverrideModeType.LOCKED) {
            throw new IllegalArgumentException("Unsupported section override mode: " + override.getOverrideMode());
          }
        }
      }
    }
    result.sort(sectionOrder());
    if (result.stream().allMatch(section -> section.getRules().isEmpty())) {
      throw new IllegalArgumentException("Workflow has no executable rules");
    }
    var sections = result.stream().map(this::section).toList();
    var instructions = statusInstructions(global, org);
    boolean intake = effectivePhotoRequired(global == null ? null : global.getIntakePhotoRequired(),
        org == null ? null : org.getIntakePhotoRequired());
    boolean finalPhoto = effectivePhotoRequired(global == null ? null : global.getFinalPhotoRequired(),
        org == null ? null : org.getFinalPhotoRequired());
    return familyType
        ? WorkflowSnapshot.familyType(globalSource, orgSource, sections, instructions, intake, finalPhoto)
        : new WorkflowSnapshot(WorkflowSnapshot.FORMAT_VERSION, globalSource, orgSource,
            sections, instructions, null, null, intake, finalPhoto);
  }

  private static boolean effectivePhotoRequired(Boolean base, Boolean override) {
    return Boolean.TRUE.equals(override != null ? override : base);
  }

  private static Map<String, String> statusInstructions(ConfigurationVersion global, ConfigurationVersion org) {
    var result = new HashMap<String, String>();
    addStatusInstructions(result, global);
    addStatusInstructions(result, org);
    return result;
  }

  private static void addStatusInstructions(Map<String, String> result, ConfigurationVersion version) {
    if (version == null || version.getMetadata() == null
        || !(version.getMetadata().get("statusInstructions") instanceof Map<?, ?> instructions)) {
      return;
    }
    for (var entry : instructions.entrySet()) {
      if (entry.getKey() instanceof String status && entry.getValue() instanceof String value && !value.isBlank()) {
        result.put(status, value);
      }
    }
  }

  ConfigurationSection mergeRules(ConfigurationSection base, ConfigurationSection override) {
    ConfigurationSection merged = new ConfigurationSection();
    merged.setId(base.getId());
    merged.setSectionDefinition(base.getSectionDefinition());
    merged.setSortOrder(base.getSortOrder());
    merged.setOverrideMode(base.getOverrideMode());
    merged.setScoreLowerCutoff(override.getScoreLowerCutoff() != null ? override.getScoreLowerCutoff() : base.getScoreLowerCutoff());
    merged.setScoreUpperCutoff(override.getScoreUpperCutoff() != null ? override.getScoreUpperCutoff() : base.getScoreUpperCutoff());
    merged.setScrapOnAllScoredRulesFail(override.getScrapOnAllScoredRulesFail() != null ? override.getScrapOnAllScoredRulesFail() : base.getScrapOnAllScoredRulesFail());
    List<ConfigSectionRule> rules = new ArrayList<>(base.getRules().stream().sorted(ruleOrder()).toList());
    for (ConfigSectionRule incoming : override.getRules().stream().sorted(ruleOrder()).toList()) {
      String incomingKey = incoming.getRule().getRuleKey();
      int existing = -1;
      for (int i = 0; i < rules.size(); i++) {
        if (Objects.equals(rules.get(i).getRule().getRuleKey(), incomingKey)) {
          existing = i;
          break;
        }
      }
      if (existing < 0) {
        rules.add(incoming);
      } else if (override.getOverrideMode() == OverrideModeType.MERGE) {
        rules.set(existing, incoming);
      } else if (override.getOverrideMode() == OverrideModeType.APPEND) {
        ConfigSectionRule updated = new ConfigSectionRule();
        updated.setRule(rules.get(existing).getRule());
        updated.setScoreWeight(rules.get(existing).getScoreWeight());
        updated.setSortOrder(incoming.getSortOrder());
        rules.set(existing, updated);
      }
    }
    merged.setRules(rules);
    return merged;
  }

  private WorkflowSnapshot.Section section(ConfigurationSection section) {
    if (section.getId() == null || section.getId() <= 0) {
      throw new IllegalArgumentException("Persisted section identity is required");
    }
    var definition = section.getSectionDefinition();
    List<WorkflowSnapshot.Rule> rules = section.getRules().stream().sorted(ruleOrder()).map(link -> {
      var rule = Objects.requireNonNull(link.getRule(), "rule");
      return new WorkflowSnapshot.Rule(rule.getRuleKey(), rule.getRuleType(), rule.getDisplayName(),
          rule.getDescription(), link.getScoreWeight(), rule.getHazardousAnswer(), rule.getSafetyPriority(),
          rule.getPhotoRequired());
    }).toList();
    return new WorkflowSnapshot.Section("section:" + section.getId(), definition.getSectionKey(),
        definition.getDisplayName(), definition.getPhaseType(), rules, section.getScoreLowerCutoff(),
        section.getScoreUpperCutoff(), section.getScrapOnAllScoredRulesFail());
  }

  private WorkflowSnapshot.Source source(ConfigurationVersion version) {
    if (version.getId() == null || version.getId() <= 0 || version.getVersionNumber() == null) {
      throw new IllegalArgumentException("Persisted source version identity is required");
    }
    var sections = ordered(version).stream().map(section -> new SourceSection(section.getId(), section.getVersion(),
        new SourceDefinition(key(section), section.getSectionDefinition().getVersion(),
            section.getSectionDefinition().getDisplayName(), section.getSectionDefinition().getPhaseType(),
            section.getSectionDefinition().getOrganization() == null ? null : section.getSectionDefinition().getOrganization().getId(),
            audit(section.getSectionDefinition().getAudit())),
        section.getSortOrder(), section.getOverrideMode(), section.getRequired(), section.getScoreLowerCutoff(),
        section.getScoreUpperCutoff(), section.getScrapOnAllScoredRulesFail(), audit(section.getAudit()),
        section.getRules().stream().sorted(ruleOrder()).map(link -> new SourceRule(
            link.getRule().getId(), link.getRule().getVersion(), link.getRule().getRuleKey(),
            link.getRule().getRuleType(), link.getRule().getDisplayName(), link.getRule().getDescription(),
            link.getSortOrder(), link.getRule().getPhotoRequired(),
            link.getRule().isLockJobOnUnacceptableOutcome(), link.getRule().isSafetyRelated(),
            link.getRule().getFixable(), link.getRule().getCorrectiveAction(),
            link.getRule().getLockedOutcomeMessage(), link.getRule().isGlobal(), link.getScoreWeight(),
            link.getRule().getHazardousAnswer(), link.getRule().getSafetyPriority(),
            link.getRule().getOrganization() == null ? null : link.getRule().getOrganization().getId(),
            link.getRule().getDeviceFamily() == null ? null : link.getRule().getDeviceFamily().getId(),
            link.getRule().getRiskCharacteristic() == null ? null : link.getRule().getRiskCharacteristic().getId(),
            sourceRiskCharacteristic(link.getRule().getRiskCharacteristic()),
            audit(link.getRule().getAudit()))).toList())).toList();
    try {
      String content = objectMapper.writer().with(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
          .writeValueAsString(new SourceContent(3, version.getId(), version.getVersionNumber(), version.getVersion(),
              version.getSchemaVersion(), version.getStatus(), instant(version.getEffectiveFrom()),
              instant(version.getEffectiveTo()), version.getApprovedBy() == null ? null : version.getApprovedBy().getId(),
              instant(version.getApprovedAt()), instant(version.getPublishedAt()), version.getChangeSummary(),
              audit(version.getAudit()), sourceSet(version), version.getMetadata(),
              version.getIntakePhotoRequired(), version.getFinalPhotoRequired(),
              version.getFamilyOnlyStart(), version.getTypeUsesFamily(), sections));
      return new WorkflowSnapshot.Source(version.getId().toString(), content);
    } catch (JsonProcessingException e) {
      throw new IllegalArgumentException("Cannot serialize source configuration", e);
    }
  }

  private static void validateSource(ConfigurationVersion version, HashSet<Long> sectionIds) {
    if (!version.getMediaReferences().isEmpty()) {
      throw new IllegalArgumentException("Instructional media is unsupported");
    }
    var set = Objects.requireNonNull(version.getConfigurationSet(), "configuration set");
    if (set.getId() == null || set.getId() <= 0) {
      throw new IllegalArgumentException("Persisted configuration set identity is required");
    }
    var sectionKeys = new HashSet<String>();
    for (ConfigurationSection section : version.getConfigurationSections()) {
      if (!sectionKeys.add(key(section))) {
        throw new IllegalArgumentException("Duplicate section key: " + key(section));
      }
      if (section.getId() == null || section.getId() <= 0 || !sectionIds.add(section.getId())
          || section.getSortOrder() == null) {
        throw new IllegalArgumentException("Unique persisted section identity and order are required");
      }
      var ruleIds = new HashSet<Long>();
      var ruleKeys = new HashSet<String>();
      for (ConfigSectionRule link : section.getRules()) {
        var rule = Objects.requireNonNull(link.getRule(), "rule");
        if (!rule.getMediaReferences().isEmpty()) {
          throw new IllegalArgumentException("Instructional media is unsupported");
        }
        if (rule.getId() == null || rule.getId() <= 0 || !ruleIds.add(rule.getId())
            || rule.getRuleKey() == null || rule.getRuleKey().isBlank()
            || !ruleKeys.add(rule.getRuleKey()) || link.getSortOrder() == null
            || link.getId() == null || !Objects.equals(link.getId().configurationSectionId(), section.getId())
            || !Objects.equals(link.getId().ruleId(), rule.getId())) {
          throw new IllegalArgumentException("Unique persisted rule identities, keys and order are required");
        }
      }
    }
  }

  private static SourceSet sourceSet(ConfigurationVersion version) {
    var set = version.getConfigurationSet();
    return new SourceSet(set.getId(), set.getVersion(), set.getDisplayName(), set.getScopeType(),
        set.getDeviceType() == null ? null : set.getDeviceType().getId(),
        set.getDeviceFamily() == null ? null : set.getDeviceFamily().getId(),
        set.getOrganization() == null ? null : set.getOrganization().getId(),
        audit(set.getAudit()));
  }

  private static String instant(java.time.Instant value) {
    return value == null ? null : value.toString();
  }

  private static SourceRiskCharacteristic sourceRiskCharacteristic(
      nl.saxion.e6.recondition.domain.entity.RiskCharacteristic risk) {
    return risk == null ? null : new SourceRiskCharacteristic(risk.getId(), risk.getCode(),
        risk.getCharacteristic(), risk.getPotentialHazard(), risk.getExample());
  }

  private static SourceAudit audit(Audit audit) {
    return audit == null ? null : new SourceAudit(instant(audit.getCreatedAt()),
        audit.getCreatedBy() == null ? null : audit.getCreatedBy().getId(), instant(audit.getModifiedAt()),
        audit.getModifiedBy() == null ? null : audit.getModifiedBy().getId());
  }

  private static List<ConfigurationSection> ordered(ConfigurationVersion version) {
    return version.getConfigurationSections().stream().sorted(sectionOrder()).toList();
  }

  private static Comparator<ConfigurationSection> sectionOrder() {
    return Comparator.comparing(ConfigurationSection::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(ConfigurationSection::getId, Comparator.nullsLast(Comparator.naturalOrder()));
  }

  private static Comparator<ConfigSectionRule> ruleOrder() {
    return Comparator.comparing(ConfigSectionRule::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(link -> link.getRule().getRuleKey(), Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(link -> link.getRule().getId(), Comparator.nullsLast(Comparator.naturalOrder()));
  }

  private static String key(ConfigurationSection section) {
    return Objects.requireNonNull(Objects.requireNonNull(section.getSectionDefinition(), "section definition")
        .getSectionKey(), "section key");
  }

  private record SourceContent(int formatVersion, Long id, Integer versionNumber, int recordVersion,
      String schemaVersion, Object status, String effectiveFrom, String effectiveTo, Long approvedBy,
      String approvedAt, String publishedAt, String changeSummary, SourceAudit audit, SourceSet configurationSet,
      Object metadata, Boolean intakePhotoRequired, Boolean finalPhotoRequired, boolean familyOnlyStart,
      boolean typeUsesFamily, List<SourceSection> sections) {}
  private record SourceSet(Long id, long recordVersion, String displayName, Object scopeType,
      Long deviceTypeId, Long deviceFamilyId, Long organizationId, SourceAudit audit) {}
  private record SourceAudit(String createdAt, Long createdBy, String modifiedAt, Long modifiedBy) {}
  private record SourceDefinition(String key, int recordVersion, String name, Object phase,
      Long organizationId, SourceAudit audit) {}
  private record SourceSection(Long id, int recordVersion, SourceDefinition definition, Integer order,
      OverrideModeType mode, Boolean required, java.math.BigDecimal lowerCutoff, java.math.BigDecimal upperCutoff,
      Boolean scrapOnAllScoredRulesFail, SourceAudit audit, List<SourceRule> rules) {}
  private record SourceRiskCharacteristic(Long id, String code, String characteristic,
      String potentialHazard, String example) {}
  private record SourceRule(Long id, int version, String key, Object type, String name,
      String description, Integer order, Object photoRequired, boolean lockJob, boolean safetyRelated,
      Boolean fixable, String correctiveAction, String lockedOutcomeMessage, boolean global,
      java.math.BigDecimal weight, WorkflowSnapshot.HazardousAnswer hazardousAnswer,
      WorkflowSnapshot.EscalationPriority safetyPriority,
      Long organizationId, Long deviceFamilyId, Long riskCharacteristicId,
      SourceRiskCharacteristic riskCharacteristic, SourceAudit audit) {}
}