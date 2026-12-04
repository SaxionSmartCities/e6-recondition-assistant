package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.filter.ConfigurationVersionFilter;
import nl.saxion.e6.recondition.mapping.DomainWorkflowConfigMapper;
import nl.saxion.e6.recondition.mapping.SourceConfigurationMapper;
import nl.saxion.e6.recondition.mapping.WorkflowConfigValidator;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.Logging;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.slf4j.Logger;
import org.mapstruct.factory.Mappers;

/**
 * Service bean for the management of the ledger.
 *
 * <p>TODO: Security
 *
 * @author Jaap Reitsma
 */
@ApplicationScoped
@Transactional(rollbackOn = BusinessException.class)
@Logging
public class ConfigurationService {
  public static final Integer MAX_RESULTS = 100;

  @SuppressWarnings("unused")
  @Inject
  private Logger log;

  @Inject private Validator validator;

  @Inject private ConfigurationVersionDao configurationVersionDao;

  @Inject private ConfigurationPayloadDao configurationPayloadDao;

  @Inject private ObjectMapper objectMapper;
  @Inject private SourceConfigurationMapper sourceConfigurationMapper;
  private final DomainWorkflowConfigMapper domainWorkflowConfigMapper =
      Mappers.getMapper(DomainWorkflowConfigMapper.class);

  public ConfigurationPayload getConfigurationPayloadById(Long id) throws NotFoundException {
    return configurationPayloadDao
        .find(id)
        .orElseThrow(() -> new NotFoundException("Configuration payload not found: " + id));
  }

  /**
   * Lists the ConfigurationVersions according the filter criteria.
   *
   * @param graphName the entity graph to use for retrieval.
   * @param filter the the filter to apply
   * @param cursor the cursor
   * @return A paged list of incentives
   */
  public PagedResult<ConfigurationVersion> listConfigurationVersions(
      String graphName, ConfigurationVersionFilter filter, Cursor cursor) {
    cursor.validate(MAX_RESULTS, 0);
    var constraintViolations = validator.validate(filter);
    if (!constraintViolations.isEmpty()) {
      throw new ConstraintViolationException(constraintViolations);
    }
    PagedResult<Long> ids =
        configurationVersionDao.listCountedConfigurationVersions(filter, cursor);
    List<ConfigurationVersion> results = null;
    if (ids.getTotalCount() > 0) {
      // Get the actual data
      results =
          configurationVersionDao.loadGraphs(ids.getData(), graphName, ConfigurationVersion::getId);
    }
    return new PagedResult<>(results, cursor, ids.getTotalCount());
  }

  /**
   * Retrieves the effective configuration for the given device type and organization. Site is
   * ignored for now.
   *
   * @param deviceType The device type. The object is initialized.
   * @return The ConfigurationPayload object containing the cached JSON.
   * @throws NotFoundException if the ConfigurationVersion is not in the database.
   */
  public ConfigurationPayload getEffectiveConfigurationPayload(
      DeviceType deviceType, Organization organization) throws NotFoundException {

    EffectiveConfiguration result = resolveEffectiveConfiguration(deviceType, organization);

    try {
      WorkflowConfigValidator.validateMerged(result.version());
      var workflow = domainWorkflowConfigMapper.toWorkflowConfig(result.version());
      var snapshot = new nl.saxion.e6.recondition.service.dto.EffectiveConfiguration(
          workflow, result.sources().stream().map(sourceConfigurationMapper::map).toList());
      WorkflowConfigValidator.validateSnapshot(snapshot);
      String json = objectMapper.writer().with(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
          .writeValueAsString(snapshot);

      String schemaVersion = "1.0.0";
      String checksum = calculateChecksum(json);
      ConfigurationPayload payload = configurationPayloadDao.findByChecksum(checksum)
          .orElseGet(() -> configurationPayloadDao.insertIfAbsent(json, schemaVersion, checksum));
      if (!json.equals(payload.getPayload()) || !schemaVersion.equals(payload.getSchemaVersion())) {
        throw new IllegalStateException("Configuration snapshot checksum collision or schema mismatch");
      }
      return payload;
    } catch (JsonProcessingException e) {
      log.error("Failed to serialize effective configuration", e);
      throw new RuntimeException("Error serializing configuration", e);
    }
  }

  private String calculateChecksum(String input) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder().encodeToString(hash);
    } catch (NoSuchAlgorithmException e) {
      throw new RuntimeException("SHA-256 not available", e);
    }
  }

  /**
   * Retrieves the effective configuration for the given device type and organization. Site is
   * ignored for now.
   *
   * @param deviceType The device type. The object is initialized.
   * @return The ConfigurationVersion object.
   * @throws NotFoundException if the ConfigurationVersion is not in the database.
   */
  public ConfigurationVersion createEffectiveConfigurationVersion(
      DeviceType deviceType, Organization organization) throws NotFoundException {
    return resolveEffectiveConfiguration(deviceType, organization).version();
  }

  record EffectiveConfiguration(ConfigurationVersion version, List<ConfigurationVersion> sources) {
    EffectiveConfiguration {
      sources = List.copyOf(sources);
    }
  }

  EffectiveConfiguration resolveEffectiveConfiguration(
      DeviceType deviceType, Organization organization) throws NotFoundException {
    List<ConfigurationVersion> cvs = new ArrayList<>();
    var cvOrg =
        findEffectiveForScope(
            deviceType, organization, ConfigSetScopeType.ORGANIZATION);
    cvOrg.ifPresent(cvs::add);
    // Future feature: Add site
    var cvGlobal =
        findEffectiveForScope(deviceType, null, ConfigSetScopeType.GLOBAL);
    cvGlobal.ifPresent(cvs::add);
    if (cvs.isEmpty()) {
      throw new NotFoundException(
          String.format(
              "No configuration available for type '%s', org '%s', scope '%s'",
              deviceType.getDeviceFamily() == null ? deviceType.getDisplayName() : deviceType,
              organization, ConfigSetScopeType.ORGANIZATION));
    }
    if (cvOrg.isPresent()) {
      var globalSections = cvGlobal.map(ConfigurationVersion::getConfigurationSections)
          .orElseGet(List::of);
      for (ConfigurationSection section : cvOrg.get().getConfigurationSections()) {
        var mode = section.getOverrideMode();
        String key = section.getSectionDefinition().getSectionKey();
        if ((mode == OverrideModeType.INHERIT || mode == OverrideModeType.MERGE
            || mode == OverrideModeType.APPEND || mode == OverrideModeType.LOCKED)
            && globalSections.stream().noneMatch(
                global -> key.equals(global.getSectionDefinition().getSectionKey()))) {
          throw new IllegalArgumentException(
              "Organization section '" + key + "' with mode " + mode
                  + " requires a matching global section");
        }
      }
    }
    var cvEff = cvs.getLast();
    for (int i = cvs.size() - 2; i >= 0; i--) {
      cvEff = mergeConfiguration(cvEff, cvs.get(i));
    }
    return new EffectiveConfiguration(cvEff, cvs);
  }

  private Optional<ConfigurationVersion> findEffectiveForScope(
      DeviceType deviceType, Organization organization, ConfigSetScopeType scopeType) {
    return configurationVersionDao.findEffective(deviceType, organization, scopeType)
        .or(() -> {
          var family = deviceType.getDeviceFamily();
          return family == null
              ? Optional.empty()
              : configurationVersionDao.findEffectiveForFamily(family, organization, scopeType);
        });
  }

  /**
   * Merges an organization (or site) override into a base configuration version according to the
   * resolution algorithm.
   *
   * @param cvCurr The current effective configuration (base or previous merge result).
   * @param cv The override configuration version.
   * @return A new effective ConfigurationVersion.
   */
  private ConfigurationVersion mergeConfiguration(
      ConfigurationVersion cvCurr, ConfigurationVersion cv) {
    // 1. Create a new effective version container
    ConfigurationVersion cvEff = new ConfigurationVersion();
    cvEff.setConfigurationSet(cv.getConfigurationSet());
    cvEff.setStatus(
        ConfigVersionStateType.PUBLISHED); // Perhaps use a different logic for effective version
    cvEff.setVersionNumber(cv.getVersionNumber()); // Or some other logic for effective version
    cvEff.setSchemaVersion(cv.getSchemaVersion());

    // Merge version-level metadata
    cvEff.setMetadata(deepMergeMetadata(cvCurr.getMetadata(), cv.getMetadata()));

    // Map base sections by name for easy lookup
    Map<String, ConfigurationSection> baseSections = new HashMap<>();
    for (ConfigurationSection section : cvCurr.getConfigurationSections()) {
      baseSections.put(section.getSectionDefinition().getSectionKey(), section);
    }

    List<ConfigurationSection> effectiveSections = new ArrayList<>();

    // 2. Resolve each section from the override
    for (ConfigurationSection overrideSection : cv.getConfigurationSections()) {
      String sectionName = overrideSection.getSectionDefinition().getSectionKey();
      ConfigurationSection baseSection = baseSections.remove(sectionName);

      ConfigurationSection resolvedSection = resolveSection(baseSection, overrideSection, cvEff);
      if (resolvedSection != null) {
        effectiveSections.add(resolvedSection);
      }
    }

    // 3. Add remaining base sections that were not overridden
    for (ConfigurationSection baseSection : baseSections.values()) {
      // Even if not overridden, we need to clone it for the new effective version
      ConfigurationSection clonedSection = cloneSection(baseSection, cvEff);
      effectiveSections.add(clonedSection);
    }

    // Sort sections if needed (using sortOrder)
    effectiveSections.sort(Comparator.comparing(ConfigurationSection::getSortOrder,
        Comparator.nullsLast(Comparator.naturalOrder())));
    cvEff.setConfigurationSections(effectiveSections);

    return cvEff;
  }

  private ConfigurationSection resolveSection(
      ConfigurationSection base, ConfigurationSection override, ConfigurationVersion parent) {
    // If no base exists, it's a new section added by the organization
    if (base == null) {
      return cloneSection(override, parent);
    }

    OverrideModeType mode = override.getOverrideMode();

    // LOCKED: ignore override, keep base
    if (base.getOverrideMode() == OverrideModeType.LOCKED) {
      return cloneSection(base, parent);
    }

    return switch (mode) {
      case INHERIT -> cloneSection(base, parent);
      case REPLACE -> cloneSection(override, parent);
      case MERGE -> mergeSectionRules(base, override, parent);
      case APPEND -> appendSectionRules(base, override, parent);
      case LOCKED -> cloneSection(base, parent); // Should not happen on override side typically
    };
  }

  private ConfigurationSection cloneSection(
      ConfigurationSection source, ConfigurationVersion parent) {
    ConfigurationSection target = new ConfigurationSection();
    target.setConfigurationVersion(parent);
    target.setSectionDefinition(source.getSectionDefinition());
    target.setOverrideMode(source.getOverrideMode());
    target.setRequired(source.getRequired());
    target.setSortOrder(source.getSortOrder());

    List<ConfigSectionRule> clonedRules = new ArrayList<>();
    for (ConfigSectionRule rule : source.getRules()) {
      clonedRules.add(cloneRule(rule, target));
    }
    target.setRules(clonedRules);

    return target;
  }

  private ConfigSectionRule cloneRule(ConfigSectionRule source, ConfigurationSection parent) {
    ConfigSectionRule target = new ConfigSectionRule();
    target.setConfigurationSection(parent);
    target.setRule(source.getRule());
    target.setSortOrder(source.getSortOrder());
    target.setScoreWeight(source.getScoreWeight());
    return target;
  }

  private ConfigurationSection mergeSectionRules(
      ConfigurationSection base, ConfigurationSection override, ConfigurationVersion parent) {
    ConfigurationSection target = cloneSection(base, parent);

    Map<String, ConfigSectionRule> baseRules = new HashMap<>();
    for (ConfigSectionRule rule : target.getRules()) {
      baseRules.put(rule.getRule().getRuleKey(), rule);
    }

    for (ConfigSectionRule overrideRule : override.getRules()) {
      String key = overrideRule.getRule().getRuleKey();
      if (!baseRules.containsKey(key)) {
        ConfigSectionRule added = cloneRule(overrideRule, target);
        target.getRules().add(added);
        baseRules.put(key, added);
      }
    }

    return target;
  }

  private ConfigurationSection appendSectionRules(
      ConfigurationSection base, ConfigurationSection override, ConfigurationVersion parent) {
    ConfigurationSection target = cloneSection(base, parent);

    Map<String, ConfigSectionRule> baseRules = new HashMap<>();
    for (ConfigSectionRule rule : target.getRules()) {
      baseRules.put(rule.getRule().getRuleKey(), rule);
    }

    for (ConfigSectionRule overrideRule : override.getRules()) {
      String key = overrideRule.getRule().getRuleKey();
      if (baseRules.containsKey(key)) {
        // Update existing rule (e.g. sort order or other link properties)
        ConfigSectionRule baseRule = baseRules.get(key);
        baseRule.setSortOrder(overrideRule.getSortOrder());
        // For now follow APPEND logic: concatenate and deduplicate.
      } else {
        // Add new rule
        target.getRules().add(cloneRule(overrideRule, target));
      }
    }

    // Re-sort rules
    target.getRules().sort(Comparator.comparing(ConfigSectionRule::getSortOrder,
        Comparator.nullsLast(Comparator.naturalOrder())));

    return target;
  }


  private Map<String, Object> deepMergeMetadata(
      Map<String, Object> base, Map<String, Object> override) {
    if (override == null || override.isEmpty()) {
      return base != null ? new HashMap<>(base) : new HashMap<>();
    }
    if (base == null || base.isEmpty()) {
      return new HashMap<>(override);
    }

    try {
      JsonNode baseNode = objectMapper.valueToTree(base);
      JsonNode overrideNode = objectMapper.valueToTree(override);

      if (baseNode.isObject() && overrideNode.isObject()) {
        mergeNodes((ObjectNode) baseNode, overrideNode);
        return objectMapper.convertValue(baseNode, new TypeReference<Map<String, Object>>() {});
      }
    } catch (IllegalArgumentException e) {
      log.error("Failed to merge metadata", e);
    }
    return new HashMap<>(override); // Fallback to override if merge fails
  }

  private void mergeNodes(ObjectNode mainNode, JsonNode updateNode) {
    Iterator<String> fieldNames = updateNode.fieldNames();
    while (fieldNames.hasNext()) {
      String fieldName = fieldNames.next();
      JsonNode jsonNode = mainNode.get(fieldName);

      if (jsonNode != null && jsonNode.isObject()) {
        mergeNodes((ObjectNode) jsonNode, updateNode.get(fieldName));
      } else {
        JsonNode value = updateNode.get(fieldName);
        mainNode.set(fieldName, value);
      }
    }
  }
}
