package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.Set;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.entity.ConfigSectionRule;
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
import nl.saxion.e6.recondition.repository.ConfigSectionDefinitionDao;
import nl.saxion.e6.recondition.repository.ConfigSectionRuleDao;
import nl.saxion.e6.recondition.repository.ConfigurationSectionDao;
import nl.saxion.e6.recondition.repository.ConfigurationSetDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceFamilyDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.RiskCharacteristicDao;
import nl.saxion.e6.recondition.repository.RuleDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

class DemoConfigurationSeedServiceTest {

  private DemoConfigurationSeedService seedService;
  private ConfigurationSetDao configurationSetDao;
  private ConfigurationVersionDao configurationVersionDao;
  private ConfigurationSectionDao configurationSectionDao;
  private ConfigSectionDefinitionDao configSectionDefinitionDao;
  private ConfigSectionRuleDao configSectionRuleDao;
  private RuleDao ruleDao;
  private DeviceFamilyDao deviceFamilyDao;
  private DeviceTypeDao deviceTypeDao;
  private RiskCharacteristicDao riskCharacteristicDao;

  @BeforeEach
  void setUp() throws Exception {
    seedService = new DemoConfigurationSeedService();
    configurationSetDao = mock(ConfigurationSetDao.class);
    configurationVersionDao = mock(ConfigurationVersionDao.class);
    configurationSectionDao = mock(ConfigurationSectionDao.class);
    configSectionDefinitionDao = mock(ConfigSectionDefinitionDao.class);
    configSectionRuleDao = mock(ConfigSectionRuleDao.class);
    ruleDao = mock(RuleDao.class);
    deviceFamilyDao = mock(DeviceFamilyDao.class);
    deviceTypeDao = mock(DeviceTypeDao.class);
    riskCharacteristicDao = mock(RiskCharacteristicDao.class);

    inject(seedService, "log", mock(Logger.class));
    inject(seedService, "seedEnabled", true);
    inject(seedService, "configurationSetDao", configurationSetDao);
    inject(seedService, "configurationVersionDao", configurationVersionDao);
    inject(seedService, "configurationSectionDao", configurationSectionDao);
    inject(seedService, "configSectionDefinitionDao", configSectionDefinitionDao);
    inject(seedService, "configSectionRuleDao", configSectionRuleDao);
    inject(seedService, "ruleDao", ruleDao);
    inject(seedService, "deviceFamilyDao", deviceFamilyDao);
    inject(seedService, "deviceTypeDao", deviceTypeDao);
    inject(seedService, "riskCharacteristicDao", riskCharacteristicDao);
  }

  @Test
  void onFirstLoginIgnoresNullEventOrUser() {
    seedService.onFirstLogin(null);
    seedService.onFirstLogin(new UserFirstLoginEvent(null));

    verify(configurationSetDao, never()).hasConfigurationsForOrganization(anyLong());
  }

  @Test
  void seedOrganizationIfNeededSkipsWhenDisabled() throws Exception {
    inject(seedService, "seedEnabled", false);
    User user = createUser(100L, 200L);

    boolean seeded = seedService.seedOrganizationIfNeeded(user);

    assertFalse(seeded);
    verify(configurationSetDao, never()).hasConfigurationsForOrganization(anyLong());
  }

  @Test
  void seedOrganizationIfNeededSkipsWhenOrganizationAlreadyHasConfigurations() {
    User user = createUser(100L, 200L);
    when(configurationSetDao.hasConfigurationsForOrganization(200L)).thenReturn(true);

    boolean seeded = seedService.seedOrganizationIfNeeded(user);

    assertFalse(seeded);
    verify(deviceFamilyDao, never()).findByDisplayName(anyString());
  }

  @Test
  void seedOrganizationIfNeededCreatesVacuumConfigurationsWhenNoneExist() {
    User user = createUser(100L, 200L);
    when(configurationSetDao.hasConfigurationsForOrganization(200L)).thenReturn(false);

    DeviceFamily family = new DeviceFamily();
    family.setId(10L);
    family.setDisplayName("Vacuum Cleaners");
    when(deviceFamilyDao.findByDisplayName("Vacuum Cleaners")).thenReturn(Optional.of(family));

    DeviceType type = new DeviceType();
    type.setId(20L);
    type.setDisplayName("Water vacuum cleaner");
    when(deviceTypeDao.findByDisplayNameAndFamily("Water vacuum cleaner", 10L))
        .thenReturn(Optional.of(type));

    RiskCharacteristic mains = new RiskCharacteristic();
    mains.setId(1L);
    mains.setCode("MAINS_VOLTAGE_EXPOSURE");
    when(riskCharacteristicDao.findByCode("MAINS_VOLTAGE_EXPOSURE")).thenReturn(Optional.of(mains));

    RiskCharacteristic battery = new RiskCharacteristic();
    battery.setId(2L);
    battery.setCode("BATTERY_PRESENT");
    when(riskCharacteristicDao.findByCode("BATTERY_PRESENT")).thenReturn(Optional.of(battery));

    when(configSectionDefinitionDao.find(anyString())).thenReturn(Optional.empty());
    when(configSectionDefinitionDao.save(any(ConfigSectionDefinition.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    when(ruleDao.save(any(Rule.class))).thenAnswer(inv -> {
      Rule r = inv.getArgument(0);
      r.setId(99L);
      return r;
    });

    when(configurationSetDao.save(any(ConfigurationSet.class))).thenAnswer(inv -> {
      ConfigurationSet cs = inv.getArgument(0);
      cs.setId(101L);
      return cs;
    });

    when(configurationVersionDao.save(any(ConfigurationVersion.class))).thenAnswer(inv -> {
      ConfigurationVersion cv = inv.getArgument(0);
      cv.setId(201L);
      return cv;
    });

    when(configurationSectionDao.save(any(ConfigurationSection.class))).thenAnswer(inv -> {
      ConfigurationSection s = inv.getArgument(0);
      s.setId(301L);
      return s;
    });

    boolean seeded = seedService.seedOrganizationIfNeeded(user);

    assertTrue(seeded);
    // 7 section definitions
    verify(configSectionDefinitionDao, times(7)).save(any(ConfigSectionDefinition.class));
    // 13 rules
    verify(ruleDao, times(13)).save(any(Rule.class));
    // 2 configuration sets (Household & Water vacuum cleaners)
    verify(configurationSetDao, times(2)).save(any(ConfigurationSet.class));
    // 2 configuration versions
    verify(configurationVersionDao, times(2)).save(any(ConfigurationVersion.class));
    // 5 configuration sections (3 for Household, 2 for Water vacuum)
    verify(configurationSectionDao, times(5)).save(any(ConfigurationSection.class));
    // 13 section rules (11 for Household, 2 for Water vacuum)
    verify(configSectionRuleDao, times(13)).save(any(ConfigSectionRule.class));
  }

  @Test
  void seedOrganizationIfNeededSkipsGracefullyWhenVacuumFamilyMissing() {
    User user = createUser(100L, 200L);
    when(configurationSetDao.hasConfigurationsForOrganization(200L)).thenReturn(false);
    when(deviceFamilyDao.findByDisplayName("Vacuum Cleaners")).thenReturn(Optional.empty());

    boolean seeded = seedService.seedOrganizationIfNeeded(user);

    assertFalse(seeded);
    verify(configurationSetDao, never()).save(any());
  }

  @Test
  void seedOrganizationIfNeededSkipsWhenUserIsNotSupervisorOrAdmin() throws Exception {
    User noRolesUser = createUser(100L, 200L, Set.of());
    assertFalse(seedService.seedOrganizationIfNeeded(noRolesUser));

    User operatorUser = createUser(101L, 200L, Set.of("operator"));
    assertFalse(seedService.seedOrganizationIfNeeded(operatorUser));

    User technicianUser = createUser(102L, 200L, Set.of("technician"));
    assertFalse(seedService.seedOrganizationIfNeeded(technicianUser));

    User nullRolesUser = createUser(103L, 200L);
    inject(nullRolesUser, "roles", null);
    assertFalse(seedService.seedOrganizationIfNeeded(nullRolesUser));

    verify(configurationSetDao, never()).hasConfigurationsForOrganization(anyLong());
  }

  @Test
  void seedOrganizationIfNeededSucceedsForAdministrator() {
    User adminUser = createUser(100L, 200L, Set.of("administrator"));
    when(configurationSetDao.hasConfigurationsForOrganization(200L)).thenReturn(false);

    DeviceFamily family = new DeviceFamily();
    family.setId(10L);
    family.setDisplayName("Vacuum Cleaners");
    when(deviceFamilyDao.findByDisplayName("Vacuum Cleaners")).thenReturn(Optional.of(family));

    DeviceType type = new DeviceType();
    type.setId(20L);
    type.setDisplayName("Water vacuum cleaner");
    when(deviceTypeDao.findByDisplayNameAndFamily("Water vacuum cleaner", 10L))
        .thenReturn(Optional.of(type));

    when(riskCharacteristicDao.findByCode(anyString())).thenReturn(Optional.empty());
    when(configSectionDefinitionDao.find(anyString())).thenReturn(Optional.empty());
    when(configSectionDefinitionDao.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(ruleDao.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(configurationSetDao.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(configurationVersionDao.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(configurationSectionDao.save(any())).thenAnswer(inv -> inv.getArgument(0));

    boolean seeded = seedService.seedOrganizationIfNeeded(adminUser);

    assertTrue(seeded);
    verify(configurationSetDao, times(2)).save(any(ConfigurationSet.class));
  }

  private User createUser(Long userId, Long orgId) {
    return createUser(userId, orgId, Set.of("supervisor"));
  }

  private User createUser(Long userId, Long orgId, Set<String> roles) {
    Organization org = new Organization();
    org.setId(orgId);
    org.setCode("test-org");
    org.setDisplayName("Test Org");

    User user = new User();
    user.setId(userId);
    user.setEmail("user@test.org");
    user.setOrganization(org);
    if (roles != null) {
      user.setRoles(roles);
    }
    return user;
  }

  private void inject(Object target, String fieldName, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(fieldName);
    field.setAccessible(true);
    field.set(target, value);
  }
}
