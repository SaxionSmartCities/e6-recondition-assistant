package nl.saxion.e6.recondition.domain;

/** Defines the mode used to resolve overrides for configuration sections. */
public enum OverrideModeType {
  /**
   * Use the base configuration value exactly as defined. No changes from the organization layer are
   * applied to this section or its rules.
   */
  INHERIT,

  /**
   * Completely replace the base section and all its associated rules with organization-specific
   * content. The base rules for this section are ignored entirely in the effective configuration.
   */
  REPLACE,

  /**
   * Combine base attributes with organization-specific attributes. This mode primarily affects
   * structured data like rule metadata (JSONB). It performs a deep-merge where the organization's
   * keys take precedence over base keys, while preserving unique base attributes.
   */
  MERGE,

  /**
   * Add organization-specific rules to the existing set of base rules. This mode is used for
   * collections (lists) of rules within a section. The resolution engine concatenates the lists and
   * deduplicates them based on the stable {@code ruleKey}. If an organization appends a rule with a
   * key already present in the base, the organization's definition updates the base entry.
   */
  APPEND,

  /**
   * The section is locked at the global level and cannot be overridden by any organization. Any
   * attempt to provide an override for a locked section will be ignored during the effective
   * configuration resolution.
   */
  LOCKED
}
