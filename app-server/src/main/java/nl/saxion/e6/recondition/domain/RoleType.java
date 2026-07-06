package nl.saxion.e6.recondition.domain;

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
  ADMINISTRATOR
}
