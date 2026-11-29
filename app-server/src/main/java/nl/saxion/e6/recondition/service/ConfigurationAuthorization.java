package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ForbiddenException;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.security.SecurityIdentity;

@ApplicationScoped
public class ConfigurationAuthorization {
  @Inject private SecurityIdentity identity;

  record Access(boolean admin, Long organizationId) {}

  Access access() {
    User user = identity.getRealUser();
    if (identity.isAnonymous() || user == null || user.getStatus() != UserStatusType.ACTIVE) {
      throw new ForbiddenException();
    }
    if (!hasRole(user, "ADMINISTRATOR") && !hasRole(user, "SUPERVISOR")) {
      throw new ForbiddenException();
    }
    Organization organization = user.getOrganization();
    return new Access(hasRole(user, "ADMINISTRATOR"), organization == null ? null : organization.getId());
  }

  boolean ownerVisible(Access access, Organization owner) {
    return access.admin() || owner == null
        || (access.organizationId() != null && Objects.equals(access.organizationId(), owner.getId()));
  }

  boolean setVisible(Access access, ConfigurationSet set) {
    if (access.admin()) return true;
    if (set.getScopeType() == ConfigSetScopeType.GLOBAL) return set.getOrganization() == null;
    return set.getScopeType() == ConfigSetScopeType.ORGANIZATION
        && set.getOrganization() != null && ownerVisible(access, set.getOrganization());
  }

  boolean versionVisible(Access access, ConfigurationVersion version) {
    ConfigurationSet set = version.getConfigurationSet();
    return setVisible(access, set)
        && (access.admin() || set.getScopeType() != ConfigSetScopeType.GLOBAL
            || version.getStatus() != ConfigVersionStateType.DRAFT);
  }

  void authorizeRuleOwner(Organization owner) {
    Access access = access();
    if (!access.admin() && (owner == null || access.organizationId() == null
        || !Objects.equals(access.organizationId(), owner.getId()))) {
      throw new ForbiddenException();
    }
  }

  void authorize(ConfigSetScopeType scope, Long organizationId) {
    Access access = access();
    if (access.admin()) return;
    if (scope == ConfigSetScopeType.ORGANIZATION && access.organizationId() != null
        && Objects.equals(organizationId, access.organizationId())
        && hasRole(identity.getRealUser(), "SUPERVISOR")) return;
    throw new ForbiddenException();
  }

  private boolean hasRole(User user, String role) {
    return user.getRoles() != null && user.getRoles().stream().anyMatch(role::equalsIgnoreCase);
  }
}