package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.OverrideModeType;
import nl.saxion.e6.recondition.domain.RoleType;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.domain.entity.Audit;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRuleId;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSection;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristic;
import nl.saxion.e6.recondition.domain.entity.Rule;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.event.UserFirstLoginEvent;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.repository.ConfigSectionDefinitionDao;
import nl.saxion.e6.recondition.repository.ConfigSectionRuleDao;
import nl.saxion.e6.recondition.repository.ConfigurationSectionDao;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceFamilyDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.RiskCharacteristicDao;
import nl.saxion.e6.recondition.repository.RuleDao;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;

/**
 * Service that observes user first-login events and seeds default demo configuration sets and rules
 * for their organization if no configurations exist yet and the user has a supervisor or administrator role.
 */
@ApplicationScoped
public class DemoConfigurationSeedService {

  @Inject private Logger log;

  @Inject
  @ConfigProperty(name = "nl.saxion.e6.recondition.demo.seed.enabled", defaultValue = "true")
  private boolean seedEnabled;

  @Inject private ConfigurationSetDao configurationSetDao;
  @Inject private ConfigurationVersionDao configurationVersionDao;
  @Inject private ConfigurationSectionDao configurationSectionDao;
  @Inject private ConfigSectionDefinitionDao configSectionDefinitionDao;
  @Inject private ConfigSectionRuleDao configSectionRuleDao;
  @Inject private RuleDao ruleDao;
  @Inject private DeviceFamilyDao deviceFamilyDao;
  @Inject private DeviceTypeDao deviceTypeDao;
  @Inject private RiskCharacteristicDao riskCharacteristicDao;

  @Transactional(Transactional.TxType.REQUIRES_NEW)
  public void onFirstLogin(@Observes(during = TransactionPhase.AFTER_SUCCESS) UserFirstLoginEvent event) {
    if (event == null || event.user() == null) {
      return;
    }
    seedOrganizationIfNeeded(event.user());
  }

  @Transactional(Transactional.TxType.REQUIRES_NEW)
  public boolean seedOrganizationIfNeeded(User user) {
    if (!seedEnabled) {
      return false;
    }
    if (user == null || user.getOrganization() == null || user.getOrganization().getId() == null) {
      return false;
    }
    if (!isSupervisorOrAdmin(user)) {
      log.debug(
          "User {} does not have supervisor or administrator role; skipping demo configuration seed.",
          user.getEmail());
      return false;
    }
    Organization organization = user.getOrganization();
    Long organizationId = organization.getId();

    if (configurationSetDao.hasConfigurationsForOrganization(organizationId)) {
      return false;
    }

    log.info(
        "Seeding demo configuration for organization {} ({}) triggered by supervisor/admin {}",
        organization.getDisplayName(),
        organization.getCode(),
        user.getEmail());

    try {
      return seedVacuumCleanerExample(user, organization);
    } catch (Exception e) {
      log.error("Failed to seed demo configuration for organization {}", organization.getId(), e);
      return false;
    }
  }

  private boolean isSupervisorOrAdmin(User user) {
    if (user == null || user.getRoles() == null) {
      return false;
    }
    return user.getRoles().stream()
        .anyMatch(
            role ->
                RoleType.SUPERVISOR.name().equalsIgnoreCase(role)
                    || RoleType.ADMINISTRATOR.name().equalsIgnoreCase(role));
  }

  private boolean seedVacuumCleanerExample(User user, Organization organization) {
    Optional<DeviceFamily> vacuumFamilyOpt = deviceFamilyDao.findByDisplayName("Vacuum Cleaners");
    if (vacuumFamilyOpt.isEmpty()) {
      log.warn("Device family 'Vacuum Cleaners' not found; skipping demo configuration seed.");
      return false;
    }
    DeviceFamily vacuumFamily = vacuumFamilyOpt.get();

    Optional<DeviceType> waterVacuumTypeOpt =
        deviceTypeDao.findByDisplayNameAndFamily("Water vacuum cleaner", vacuumFamily.getId());
    if (waterVacuumTypeOpt.isEmpty()) {
      log.warn("Device type 'Water vacuum cleaner' not found; skipping demo configuration seed.");
      return false;
    }
    DeviceType waterVacuumType = waterVacuumTypeOpt.get();

    RiskCharacteristic mainsVoltage =
        riskCharacteristicDao.findByCode("MAINS_VOLTAGE_EXPOSURE").orElse(null);
    RiskCharacteristic batteryPresent =
        riskCharacteristicDao.findByCode("BATTERY_PRESENT").orElse(null);

    // 1. Ensure section definitions exist
    Map<String, ConfigSectionDefinition> definitions = ensureSectionDefinitions(user, organization);

    // 2. Create organization rules
    Map<String, Rule> rules = createRules(user, organization, vacuumFamily, mainsVoltage, batteryPresent);

    // 3. Create Household vacuum cleaners configuration set (Family scope)
    createHouseholdVacuumConfiguration(user, organization, vacuumFamily, definitions, rules);

    // 4. Create Water vacuum cleaners configuration set (Type scope)
    createWaterVacuumConfiguration(user, organization, waterVacuumType, definitions, rules);

    return true;
  }

  private Map<String, ConfigSectionDefinition> ensureSectionDefinitions(
      User user, Organization organization) {
    Map<String, ConfigSectionDefinition> definitions = new HashMap<>();
    definitions.put(
        "safety-gate",
        getOrCreateSectionDefinition(user, organization, "safety-gate", "Safety Gate", WorkflowPhaseType.SAFETY_CHECK));
    definitions.put(
        "visual-inspection",
        getOrCreateSectionDefinition(user, organization, "visual-inspection", "Visual Inspection", WorkflowPhaseType.INSPECTION));
    definitions.put(
        "functional-test",
        getOrCreateSectionDefinition(user, organization, "functional-test", "Functional Test", WorkflowPhaseType.INSPECTION));
    definitions.put(
        "performance-validation",
        getOrCreateSectionDefinition(user, organization, "performance-validation", "Performance Validation", WorkflowPhaseType.INSPECTION));
    definitions.put(
        "corrective-actions",
        getOrCreateSectionDefinition(user, organization, "corrective-actions", "Corrective Actions", WorkflowPhaseType.ACTION));
    definitions.put(
        "reassembly",
        getOrCreateSectionDefinition(user, organization, "reassembly", "Reassembly", WorkflowPhaseType.INSPECTION));
    definitions.put(
        "final-quality-gate",
        getOrCreateSectionDefinition(user, organization, "final-quality-gate", "Final Quality Gate", WorkflowPhaseType.INSPECTION));
    return definitions;
  }

  private ConfigSectionDefinition getOrCreateSectionDefinition(
      User user, Organization organization, String key, String displayName, WorkflowPhaseType phaseType) {
    Optional<ConfigSectionDefinition> existing = configSectionDefinitionDao.find(key);
    if (existing.isPresent()) {
      return existing.get();
    }
    ConfigSectionDefinition def = new ConfigSectionDefinition();
    def.setSectionKey(key);
    def.setDisplayName(displayName);
    def.setPhaseType(phaseType);
    def.setOrganization(organization);
    def.setAudit(createAudit(user));
    return configSectionDefinitionDao.save(def);
  }

  private Map<String, Rule> createRules(
      User user,
      Organization organization,
      DeviceFamily vacuumFamily,
      RiskCharacteristic mainsVoltage,
      RiskCharacteristic batteryPresent) {
    Map<String, Rule> rules = new HashMap<>();

    rules.put(
        "power_cable",
        createRule(
            user,
            organization,
            "power_cable",
            RuleType.SAFETY_GATE,
            "Power Cable Damage",
            "Is the power cable, plug, or battery connector damaged?",
            WorkflowSnapshot.HazardousAnswer.YES,
            null,
            mainsVoltage));

    rules.put(
        "burnt_smell",
        createRule(
            user,
            organization,
            "burnt_smell",
            RuleType.SAFETY_GATE,
            "Burning or Melting Signs",
            "Are there signs of burning, melting, or strong burnt smell?",
            WorkflowSnapshot.HazardousAnswer.YES,
            null,
            mainsVoltage));

    rules.put(
        "leaking_battery",
        createRule(
            user,
            organization,
            "leaking_battery",
            RuleType.SAFETY_GATE,
            "Battery Damage or Leakage",
            "Is the battery swollen, leaking, or cracked?",
            WorkflowSnapshot.HazardousAnswer.YES,
            null,
            batteryPresent));

    rules.put(
        "liquid_inside",
        createRule(
            user,
            organization,
            "liquid_inside",
            RuleType.SAFETY_GATE,
            "Internal Liquid Ingress",
            "Is liquid visible inside the dust compartment or motor area?",
            WorkflowSnapshot.HazardousAnswer.YES,
            null,
            mainsVoltage));

    rules.put(
        "housing",
        createRule(
            user,
            organization,
            "housing",
            RuleType.INSPECTION_POINT,
            "Housing (Cracks/Seams)",
            "Instructions for housing inspection",
            null,
            null,
            null));

    rules.put(
        "wheels",
        createRule(
            user,
            organization,
            "wheels",
            RuleType.INSPECTION_POINT,
            "Wheels (Rotation)",
            "Instructions for wheels inspection",
            null,
            null,
            null));

    rules.put(
        "buttons",
        createRule(
            user,
            organization,
            "buttons",
            RuleType.INSPECTION_POINT,
            "Buttons / Switch",
            "Instructions for buttons inspection",
            null,
            null,
            null));

    rules.put(
        "hose",
        createRule(
            user,
            organization,
            "hose",
            RuleType.INSPECTION_POINT,
            "Hose / Nozzle (Tears/Blockages)",
            "Instructions for hose inspection",
            null,
            vacuumFamily,
            null));

    rules.put(
        "clean_container",
        createRule(
            user,
            organization,
            "clean_container",
            RuleType.APPROVED_ACTION,
            "Clean dust container",
            "Details on cleaning",
            null,
            vacuumFamily,
            null));

    rules.put(
        "clear_blockage",
        createRule(
            user,
            organization,
            "clear_blockage",
            RuleType.APPROVED_ACTION,
            "Clear hose and nozzle blockages",
            "Details on clearing blockages",
            null,
            vacuumFamily,
            null));

    rules.put(
        "replace_filter",
        createRule(
            user,
            organization,
            "replace_filter",
            RuleType.APPROVED_ACTION,
            "Replace filter (pre-approved type only)",
            "Details on filter replacement",
            null,
            vacuumFamily,
            null));

    rules.put(
        "clean_brush",
        createRule(
            user,
            organization,
            "clean_brush",
            RuleType.APPROVED_ACTION,
            "Remove wrapped debris from brush roll (manual)",
            "Details on brush cleaning",
            null,
            vacuumFamily,
            null));

    rules.put(
        "serial_number",
        createRule(
            user,
            organization,
            "serial_number",
            RuleType.INSPECTION_POINT,
            "Serial Number Tag",
            "Is Serial Number Tag present?",
            null,
            null,
            null));

    return rules;
  }

  private Rule createRule(
      User user,
      Organization organization,
      String ruleKey,
      RuleType ruleType,
      String displayName,
      String prompt,
      WorkflowSnapshot.HazardousAnswer hazardousAnswer,
      DeviceFamily deviceFamily,
      RiskCharacteristic riskCharacteristic) {
    Rule rule = new Rule();
    rule.setRuleKey(ruleKey);
    rule.setRuleType(ruleType);
    rule.setDisplayName(displayName);
    rule.setPrompt(prompt);
    rule.setHazardousAnswer(hazardousAnswer);
    rule.setOrganization(organization);
    rule.setDeviceFamily(deviceFamily);
    rule.setRiskCharacteristic(riskCharacteristic);
    rule.setAudit(createAudit(user));
    return ruleDao.save(rule);
  }

  private void createHouseholdVacuumConfiguration(
      User user,
      Organization organization,
      DeviceFamily vacuumFamily,
      Map<String, ConfigSectionDefinition> definitions,
      Map<String, Rule> rules) {
    ConfigurationSet configSet = new ConfigurationSet();
    configSet.setDisplayName("Household vacuum cleaners");
    configSet.setScopeType(ConfigSetScopeType.ORGANIZATION);
    configSet.setOrganization(organization);
    configSet.setDeviceFamily(vacuumFamily);
    configSet.setAudit(createAudit(user));
    configSet = configurationSetDao.save(configSet);

    ConfigurationVersion version = new ConfigurationVersion();
    version.setConfigurationSet(configSet);
    version.setVersionNumber(1);
    version.setStatus(ConfigVersionStateType.PUBLISHED);
    version.setPublishedAt(Instant.now());
    version.setChangeSummary("Initial version");
    version.setSchemaVersion("1.0.0");
    version.setFamilyOnlyStart(true);
    version.setTypeUsesFamily(true);
    version.setAudit(createAudit(user));
    version = configurationVersionDao.save(version);

    // Safety Gate section
    ConfigurationSection safetySection =
        createSection(user, version, definitions.get("safety-gate"), OverrideModeType.REPLACE, true, 10);
    linkRule(safetySection, rules.get("power_cable"), 10);
    linkRule(safetySection, rules.get("burnt_smell"), 20);
    linkRule(safetySection, rules.get("leaking_battery"), 30);
    linkRule(safetySection, rules.get("liquid_inside"), 40);

    // Visual Inspection section
    ConfigurationSection visualSection =
        createSection(user, version, definitions.get("visual-inspection"), OverrideModeType.MERGE, true, 20);
    linkRule(visualSection, rules.get("housing"), 10);
    linkRule(visualSection, rules.get("wheels"), 20);
    linkRule(visualSection, rules.get("buttons"), 30);
    linkRule(visualSection, rules.get("hose"), 40);

    // Corrective Actions section
    ConfigurationSection correctiveSection =
        createSection(user, version, definitions.get("corrective-actions"), OverrideModeType.MERGE, true, 30);
    linkRule(correctiveSection, rules.get("clean_container"), 10);
    linkRule(correctiveSection, rules.get("clear_blockage"), 20);
    linkRule(correctiveSection, rules.get("clean_brush"), 40);
  }

  private void createWaterVacuumConfiguration(
      User user,
      Organization organization,
      DeviceType waterVacuumType,
      Map<String, ConfigSectionDefinition> definitions,
      Map<String, Rule> rules) {
    ConfigurationSet configSet = new ConfigurationSet();
    configSet.setDisplayName("Water vacuum cleaners");
    configSet.setScopeType(ConfigSetScopeType.ORGANIZATION);
    configSet.setOrganization(organization);
    configSet.setDeviceType(waterVacuumType);
    configSet.setAudit(createAudit(user));
    configSet = configurationSetDao.save(configSet);

    ConfigurationVersion version = new ConfigurationVersion();
    version.setConfigurationSet(configSet);
    version.setVersionNumber(1);
    version.setStatus(ConfigVersionStateType.PUBLISHED);
    version.setPublishedAt(Instant.now());
    version.setChangeSummary(
        "Water vacuum cleaner: Added Serial Number check and added filter replacement.");
    version.setSchemaVersion("1.0.0");
    version.setFamilyOnlyStart(true);
    version.setTypeUsesFamily(true);
    version.setAudit(createAudit(user));
    version = configurationVersionDao.save(version);

    // Visual Inspection section
    ConfigurationSection visualSection =
        createSection(user, version, definitions.get("visual-inspection"), OverrideModeType.MERGE, true, 20);
    linkRule(visualSection, rules.get("serial_number"), 5);

    // Corrective Actions section
    ConfigurationSection correctiveSection =
        createSection(user, version, definitions.get("corrective-actions"), OverrideModeType.MERGE, true, 30);
    linkRule(correctiveSection, rules.get("replace_filter"), 30);
  }

  private ConfigurationSection createSection(
      User user,
      ConfigurationVersion version,
      ConfigSectionDefinition definition,
      OverrideModeType overrideMode,
      boolean required,
      int sortOrder) {
    ConfigurationSection section = new ConfigurationSection();
    section.setConfigurationVersion(version);
    section.setSectionDefinition(definition);
    section.setOverrideMode(overrideMode);
    section.setRequired(required);
    section.setSortOrder(sortOrder);
    section.setAudit(createAudit(user));
    return configurationSectionDao.save(section);
  }

  private void linkRule(ConfigurationSection section, Rule rule, int sortOrder) {
    if (section == null || rule == null) {
      return;
    }
    ConfigSectionRule link = new ConfigSectionRule();
    link.setId(new ConfigSectionRuleId(section.getId(), rule.getId()));
    link.setConfigurationSection(section);
    link.setRule(rule);
    link.setSortOrder(sortOrder);
    configSectionRuleDao.save(link);
  }

  private Audit createAudit(User user) {
    Audit audit = new Audit();
    audit.setCreatedAt(Instant.now());
    audit.setCreatedBy(user);
    audit.setModifiedAt(Instant.now());
    audit.setModifiedBy(user);
    return audit;
  }
}
