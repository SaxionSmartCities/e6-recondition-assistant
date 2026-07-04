package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.domain.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.ConfigurationSection;
import nl.saxion.e6.recondition.domain.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.domain.Rule;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.filter.ConfigurationVersionFilter;
import nl.saxion.e6.recondition.mapping.ConfigurationVersionMapper;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.Logging;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;

/**
 * Stateless bean for the management of the ledger.
 *
 * <p>TODO: Security
 *
 * @author Jaap Reitsma
 */
@Stateless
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
  @Inject private ConfigurationVersionMapper configurationVersionMapper;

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

    // 1. Identify the effective version (currently we use the latest published one for the context)
    // For simplicity, we assume createEffectiveConfigurationVersion logic identifies the base
    // version
    // but in a real scenario, we might want to tie the payload to the specific version set.
    // However, the effective configuration is a RESULT of merging multiple versions.
    // The requirement says "cached in the database as ConfigurationPayload".
    // ConfigurationPayload is linked 1:1 with ConfigurationVersion.
    // We'll tie it to the most specific published version (Organization-level if it exists, else
    // Global).

    var cvOrg =
        configurationVersionDao.findEffective(
            deviceType, organization, ConfigSetScopeType.ORGANIZATION);
    var cvGlobal =
        configurationVersionDao.findEffective(deviceType, null, ConfigSetScopeType.GLOBAL);

    ConfigurationVersion targetVersion = cvOrg.orElse(cvGlobal.orElse(null));

    if (targetVersion == null) {
      throw new NotFoundException(
          String.format(
              "No configuration available for type '%s', org '%s'",
              deviceType.getDisplayName(), organization != null ? organization.getCode() : "null"));
    }

    // 2. Check cache
    ConfigurationPayload payload = configurationPayloadDao.find(targetVersion.getId()).orElse(null);
    if (payload != null) {
      return payload;
    }

    // 3. Calculate if not cached
    ConfigurationVersion effectiveVersion =
        createEffectiveConfigurationVersion(deviceType, organization);

    try {
      var apiCv = configurationVersionMapper.mapEffectiveConfiguration(effectiveVersion);
      String json = objectMapper.writeValueAsString(apiCv);

      payload = new ConfigurationPayload();
      payload.setConfigurationVersion(targetVersion);
      payload.setPayload(json);
      payload.setSchemaVersion("1.0.0"); // TODO: Configurable schema version
      payload.setChecksum(calculateChecksum(json));

      configurationPayloadDao.save(payload);
      return payload;
    } catch (JsonProcessingException e) {
      log.error("Failed to serialize effective configuration", e);
      throw new RuntimeException("Error serializing configuration", e);
    }
  }

  private String calculateChecksum(String input) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(input.getBytes());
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
    List<ConfigurationVersion> cvs = new ArrayList<>();
    var cvGlobal =
        configurationVersionDao.findEffective(deviceType, null, ConfigSetScopeType.GLOBAL);
    cvGlobal.ifPresent(cvs::add);
    var cvOrg =
        configurationVersionDao.findEffective(
            deviceType, organization, ConfigSetScopeType.ORGANIZATION);
    cvOrg.ifPresent(cvs::add);
    // Future feature: Add site
    if (cvs.isEmpty()) {
      throw new NotFoundException(
          String.format(
              "No configuration available for type '%s', org '%s', scope '%s'",
              deviceType, organization, ConfigSetScopeType.ORGANIZATION));
    }
    var cvEff = cvs.removeFirst();
    cvEff.getSourceConfigurations().addFirst(cvEff);
    while (!cvs.isEmpty()) {
      var cv = cvs.removeFirst();
      cvEff = mergeConfiguration(cvEff, cv);
    }
    return cvEff;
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
    cvEff.getSourceConfigurations().addAll(cvCurr.getSourceConfigurations());
    cvEff.getSourceConfigurations().addFirst(cv);
    cvEff.setConfigurationSet(cv.getConfigurationSet());
    cvEff.setStatus(
        ConfigVersionStateType.PUBLISHED); // Perhaps use a different logic for effective version
    cvEff.setVersionNumber(cv.getVersionNumber()); // Or some other logic for effective version
    cvEff.setIncludedVariants(
        StringUtils.defaultIfBlank(cv.getIncludedVariants(), cvCurr.getIncludedVariants()));
    cvEff.setExcludedVariants(
        StringUtils.defaultIfBlank(cv.getExcludedVariants(), cvCurr.getExcludedVariants()));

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
    effectiveSections.sort(Comparator.comparingInt(ConfigurationSection::getSortOrder));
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
      case MERGE -> mergeSectionMetadata(base, override, parent);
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
    return target;
  }

  private ConfigurationSection mergeSectionMetadata(
      ConfigurationSection base, ConfigurationSection override, ConfigurationVersion parent) {
    ConfigurationSection target = cloneSection(base, parent);

    // Merge rules - for MERGE mode, we apply it to rule metadata if rules match
    Map<String, ConfigSectionRule> baseRules = new HashMap<>();
    for (ConfigSectionRule rule : target.getRules()) {
      baseRules.put(rule.getRule().getRuleKey(), rule);
    }

    for (ConfigSectionRule overrideRule : override.getRules()) {
      String key = overrideRule.getRule().getRuleKey();
      ConfigSectionRule baseRule = baseRules.get(key);

      if (baseRule != null) {
        // Deep merge rule metadata
        Map<String, Object> mergedMetadata =
            deepMergeMetadata(
                baseRule.getRule().getMetadata(), overrideRule.getRule().getMetadata());

        // We need a way to store this merged metadata.
        // In this model, Rule is shared. If we change it, it affects everyone.
        // The design doc says "resolve rules... Update/Add/Remove".
        // If we want per-version metadata overrides, we might need a new Rule or a
        // different table.
        // However, pseudo-code is allowed.
        Rule effectiveRuleDef = cloneRuleEntity(baseRule.getRule());
        effectiveRuleDef.setMetadata(mergedMetadata);
        baseRule.setRule(effectiveRuleDef);
      } else {
        // Rule not in base, add it
        target.getRules().add(cloneRule(overrideRule, target));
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
        // Also merge metadata if it's supposed to be a hybrid?
        // For now follow APPEND logic: concatenate and deduplicate.
      } else {
        // Add new rule
        target.getRules().add(cloneRule(overrideRule, target));
      }
    }

    // Re-sort rules
    target.getRules().sort(Comparator.comparingInt(ConfigSectionRule::getSortOrder));

    return target;
  }

  private Rule cloneRuleEntity(Rule source) {
    Rule target = new Rule();
    target.setRuleKey(source.getRuleKey());
    target.setRuleType(source.getRuleType());
    target.setDisplayName(source.getDisplayName());
    target.setDescription(source.getDescription());
    if (source.getMetadata() != null) {
      target.setMetadata(new HashMap<>(source.getMetadata()));
    }
    target.setGlobal(source.isGlobal());
    target.setOrganization(source.getOrganization());
    target.setDeviceFamily(source.getDeviceFamily());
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
