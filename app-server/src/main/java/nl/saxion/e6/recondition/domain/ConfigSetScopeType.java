package nl.saxion.e6.recondition.domain;

/** Defines the type of the scope of a configuration set. */
public enum ConfigSetScopeType {
  /** The global configuration set. */
  GLOBAL,

  /** The scope for the configuration set is the organization. */
  ORGANIZATION,

  /** The scope for the configuration set is a specific site of the organization. */
  SITE,
}
