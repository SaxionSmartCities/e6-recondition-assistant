package nl.saxion.e6.recondition.domain;

/** Defines the type of status of an organization. */
public enum OrgStatusType {
  /** The organization is active. */
  ACTIVE,

  /** The organization status is not active. User of inactive organizations cannot login. */
  INACTIVE,
}
