package nl.saxion.e6.recondition.domain;

import java.util.HashSet;
import java.util.Set;

/** Defines the type of business role. */
public enum RoleType {
  /** A role for executing the basic recondition workflow. */
  OPERATOR,

  /** A role for executing the workflow for escalated devices. */
  TECHNICIAN,

  /**
   * The end responsible within an organization. Can assign roles within an organization and modify
   * configurations.
   */
  SUPERVISOR,

  /** System administrator with full access to all data. Can assign roles to Supervisors. */
  ADMINISTRATOR;

  private final String rolename;

  RoleType() {
    this.rolename = name().toLowerCase();
  }

  public String getRolename() {
    return rolename;
  }

  public static RoleType fromRolename(String rolename) {
    return RoleType.valueOf(rolename.toUpperCase());
  }

  public static Set<RoleType> fromRealmRoles(Set<String> roles) {
    Set<RoleType> roleTypes = new HashSet<>();
    for (String role : roles) {
      roleTypes.add(RoleType.fromRolename(role));
    }
    return roleTypes;
  }
}
