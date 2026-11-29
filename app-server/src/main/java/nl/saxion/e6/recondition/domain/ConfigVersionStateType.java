package nl.saxion.e6.recondition.domain;

/**
 * Represents the current lifecycle state of a configuration version.
 *
 * <p>Relationship to {@link ConfigChangeActionType}: This enum represents the <b>State</b> (the
 * "where it is now").
 */
public enum ConfigVersionStateType {
  /** The initial state when a version is being created or modified. */
  DRAFT,

  /** The version is locked and waiting for a reviewer's decision. */
  PENDING_APPROVAL,

  /** The version has been reviewed and accepted but not yet released. */
  APPROVED,

  /** The version is currently active and can be used by devices. */
  PUBLISHED,

  /** The version is no longer active and has been replaced or deactivated. */
  RETIRED
}
