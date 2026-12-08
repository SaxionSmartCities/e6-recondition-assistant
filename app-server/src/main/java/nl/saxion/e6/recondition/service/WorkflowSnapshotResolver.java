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
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.SourceConfiguration;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot.SourceConfigurationSet;

/** Resolves and persists workflow snapshots. */
@ApplicationScoped
public class WorkflowSnapshotResolver {
  @Inject ConfigurationVersionDao versions;
  @Inject ObjectMapper objectMapper;
  @Inject ConfigurationPayloadDao payloads;
  public static final String SNAPSHOT_SCHEMA = "workflow-snapshot/3";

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
    return resolveVersions(family, type);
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

  WorkflowSnapshot resolveVersions(ConfigurationVersion family, ConfigurationVersion type) {
    if (family == null && type == null) {
      throw new IllegalArgumentException("At least one configuration is required");
    }
    var sectionIds = new HashSet<Long>();
    var sources = new ArrayList<SourceConfiguration>();
    if (family != null) {
      validateSource(family, sectionIds);
      sources.add(source(family));
    }
    if (type != null) {
      validateSource(type, sectionIds);
      sources.add(source(type));
    }
    List<ConfigurationSection> result = new ArrayList<>(family == null ? List.of() : ordered(family));
    if (type != null) {
      var overridden = new HashSet<String>();
      for (ConfigurationSection override : ordered(type)) {
        if (override.getOverrideMode() != OverrideModeType.MERGE && override.getOverrideMode() != OverrideModeType.REPLACE) {
          throw new IllegalArgumentException("Unsupported section override mode: " + override.getOverrideMode());
        }
        String key = key(override);
        List<ConfigurationSection> matches = (family == null ? List.<ConfigurationSection>of() : family.getConfigurationSections()).stream()
            .filter(section -> key(section).equals(key)).toList();
        if (matches.size() > 1 || (!matches.isEmpty() && !overridden.add(key))) {
          throw new IllegalArgumentException("Ambiguous type section override: " + key);
        }
        int index = matches.isEmpty() ? -1 : result.indexOf(matches.getFirst());
        if (index < 0) {
          if (override.getOverrideMode() != OverrideModeType.REPLACE) {
            throw new IllegalArgumentException("Section without family base requires REPLACE: " + key);
          }
          if (!override.getRules().isEmpty()) {
            result.add(override);
          }
        } else {
          ConfigurationSection base = result.get(index);
          if (override.getOverrideMode() == OverrideModeType.REPLACE) {
            if (override.getRules().isEmpty()) {
              result.remove(index);
            } else {
              result.set(index, override);
            }
          } else if (override.getOverrideMode() == OverrideModeType.MERGE) {
            result.set(index, mergeRules(base, override));
          } else {
            throw new IllegalArgumentException("Unsupported section override mode: " + override.getOverrideMode());
          }
        }
      }
    }
    var sectionOrders = new HashSet<Integer>();
    for (ConfigurationSection section : result) {
      if (section.getSortOrder() == null || !sectionOrders.add(section.getSortOrder())) {
        throw new IllegalArgumentException("Duplicate or missing effective section sortOrder: " + section.getSortOrder());
      }
      var ruleKeys = new HashSet<String>();
      var ruleOrders = new HashSet<Integer>();
      for (ConfigSectionRule link : section.getRules()) {
        var rule = Objects.requireNonNull(link.getRule(), "rule");
        if (rule.getRuleKey() == null || !ruleKeys.add(rule.getRuleKey())) {
          throw new IllegalArgumentException("Duplicate effective rule key in section " + key(section) + ": " + rule.getRuleKey());
        }
        if (link.getSortOrder() == null || !ruleOrders.add(link.getSortOrder())) {
          throw new IllegalArgumentException("Duplicate or missing effective rule sortOrder in section " + key(section) + ": " + link.getSortOrder());
        }
      }
    }
    result.sort(sectionOrder());
    if (result.stream().allMatch(section -> section.getRules().isEmpty())) {
      throw new IllegalArgumentException("Workflow has no executable rules");
    }
    var sections = result.stream().map(this::section).toList();
    var instructions = statusInstructions(family, type);
    boolean intake = effectivePhotoRequired(family == null ? null : family.getIntakePhotoRequired(),
        type == null ? null : type.getIntakePhotoRequired());
    boolean finalPhoto = effectivePhotoRequired(family == null ? null : family.getFinalPhotoRequired(),
        type == null ? null : type.getFinalPhotoRequired());
    return new WorkflowSnapshot(WorkflowSnapshot.FORMAT_VERSION, sources, sections, instructions, intake, finalPhoto);
  }

  private static boolean effectivePhotoRequired(Boolean base, Boolean override) {
    return Boolean.TRUE.equals(override != null ? override : base);
  }

  private static Map<String, String> statusInstructions(ConfigurationVersion family, ConfigurationVersion type) {
    var result = new HashMap<String, String>();
    addStatusInstructions(result, family);
    addStatusInstructions(result, type);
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
    merged.setSortOrder(override.getSortOrder() != null ? override.getSortOrder() : base.getSortOrder());
    merged.setRequired(override.getRequired() != null ? override.getRequired() : base.getRequired());
    merged.setOverrideMode(OverrideModeType.MERGE);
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
      } else {
        rules.set(existing, incoming);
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
          rule.getPhotoRequired(), rule.isScrapOnFailure(), rule.getHandlingInstructions());
    }).toList();
    return new WorkflowSnapshot.Section("section:" + section.getId(), definition.getSectionKey(),
        definition.getDisplayName(), definition.getPhaseType(), rules, section.getScoreLowerCutoff(),
        section.getScoreUpperCutoff(), section.getScrapOnAllScoredRulesFail());
  }

  private static void validateSource(ConfigurationVersion version, HashSet<Long> sectionIds) {
    if (version.getId() == null || version.getId() <= 0 || version.getVersionNumber() == null) {
      throw new IllegalArgumentException("Persisted source version identity is required");
    }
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
      if (section.getOverrideMode() == null
          || (section.getOverrideMode() != OverrideModeType.MERGE && section.getOverrideMode() != OverrideModeType.REPLACE)) {
        throw new IllegalArgumentException("Unsupported section override mode: " + section.getOverrideMode());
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

  private static SourceConfiguration source(ConfigurationVersion version) {
    var set = version.getConfigurationSet();
    return new SourceConfiguration(version.getId(), version.getVersionNumber(), version.getStatus(),
        new SourceConfigurationSet(set.getId(), set.getDisplayName(), set.getScopeType()));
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

}