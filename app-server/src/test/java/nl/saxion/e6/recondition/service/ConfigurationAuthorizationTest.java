package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import java.util.Set;
import nl.saxion.e6.recondition.domain.*;
import nl.saxion.e6.recondition.domain.entity.*;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConfigurationAuthorizationTest {
  @Mock SecurityIdentity identity;
  @InjectMocks ConfigurationAuthorization authorization;

  private User activeUser(Organization organization, String... roles) {
    User user = new User();
    user.setStatus(UserStatusType.ACTIVE);
    user.setOrganization(organization);
    user.setRoles(Set.of(roles));
    when(identity.getRealUser()).thenReturn(user);
    return user;
  }

  private Organization org(long id) {
    Organization organization = new Organization();
    organization.setId(id);
    return organization;
  }

  private ConfigurationSet set(ConfigSetScopeType scope, Organization owner) {
    ConfigurationSet set = new ConfigurationSet();
    set.setScopeType(scope);
    set.setOrganization(owner);
    return set;
  }

  private ConfigurationVersion version(ConfigurationSet set, ConfigVersionStateType state) {
    ConfigurationVersion version = new ConfigurationVersion();
    version.setConfigurationSet(set);
    version.setStatus(state);
    return version;
  }

  @Test
  void rejectsAnonymousMissingAndInactiveUsers() {
    when(identity.isAnonymous()).thenReturn(true, false, false);
    assertThrows(ForbiddenException.class, () -> authorization.access());
    assertThrows(ForbiddenException.class, () -> authorization.access());
    User user = new User();
    user.setRoles(Set.of("ADMINISTRATOR"));
    when(identity.getRealUser()).thenReturn(user);
    assertThrows(ForbiddenException.class, () -> authorization.access());
  }

  @Test
  void usesReconciledRolesCaseInsensitivelyAndOrganizationId() {
    Organization own = org(1);
    User user = activeUser(own, "sUpErViSoR");
    var access = authorization.access();
    assertFalse(access.admin());
    assertEquals(1L, access.organizationId());
    assertDoesNotThrow(() -> authorization.authorize(ConfigSetScopeType.ORGANIZATION, 1L));
    assertThrows(ForbiddenException.class, () -> authorization.authorize(ConfigSetScopeType.ORGANIZATION, 2L));
    assertThrows(ForbiddenException.class, () -> authorization.authorize(ConfigSetScopeType.GLOBAL, null));
    assertThrows(ForbiddenException.class, () -> authorization.authorize(ConfigSetScopeType.SITE, 1L));
    user.setRoles(Set.of("aDmInIsTrAtOr"));
    assertTrue(authorization.access().admin());
    assertDoesNotThrow(() -> authorization.authorize(ConfigSetScopeType.GLOBAL, null));
    assertDoesNotThrow(() -> authorization.authorize(ConfigSetScopeType.ORGANIZATION, 2L));
  }

  @Test
  void visibilityRespectsScopeOwnerAndDrafts() {
    Organization own = org(1);
    Organization other = org(2);
    User user = activeUser(own, "SUPERVISOR");
    var access = authorization.access();
    assertTrue(authorization.ownerVisible(access, null));
    assertTrue(authorization.ownerVisible(access, org(1)));
    assertFalse(authorization.ownerVisible(access, other));
    var global = set(ConfigSetScopeType.GLOBAL, null);
    var owned = set(ConfigSetScopeType.ORGANIZATION, own);
    assertTrue(authorization.setVisible(access, global));
    assertTrue(authorization.setVisible(access, owned));
    assertFalse(authorization.setVisible(access, set(ConfigSetScopeType.GLOBAL, own)));
    assertFalse(authorization.setVisible(access, set(ConfigSetScopeType.ORGANIZATION, other)));
    assertFalse(authorization.setVisible(access, set(ConfigSetScopeType.ORGANIZATION, null)));
    assertFalse(authorization.setVisible(access, set(ConfigSetScopeType.SITE, own)));
    assertFalse(authorization.versionVisible(access, version(global, ConfigVersionStateType.DRAFT)));
    assertTrue(authorization.versionVisible(access, version(global, ConfigVersionStateType.PUBLISHED)));
    assertTrue(authorization.versionVisible(access, version(owned, ConfigVersionStateType.DRAFT)));
    user.setRoles(Set.of("administrator"));
    var admin = authorization.access();
    assertTrue(authorization.ownerVisible(admin, other));
    assertTrue(authorization.setVisible(admin, set(ConfigSetScopeType.SITE, other)));
    assertTrue(authorization.versionVisible(admin, version(global, ConfigVersionStateType.DRAFT)));
  }

  @Test
  void supervisorWithoutOrganizationAndUserWithoutRoleCannotWrite() {
    User user = activeUser(null, "SUPERVISOR");
    assertThrows(ForbiddenException.class, () -> authorization.authorize(ConfigSetScopeType.ORGANIZATION, 1L));
    user.setOrganization(org(1));
    user.setRoles(Set.of());
    assertThrows(ForbiddenException.class, () -> authorization.access());
    assertThrows(ForbiddenException.class, () -> authorization.authorize(ConfigSetScopeType.ORGANIZATION, 1L));
  }
}