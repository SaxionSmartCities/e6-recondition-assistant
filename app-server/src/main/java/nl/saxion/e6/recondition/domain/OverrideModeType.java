package nl.saxion.e6.recondition.domain;

/** Defines the mode used to resolve overrides for configuration sections. */
public enum OverrideModeType {
  /**
   * Completely replace the base section and all its associated rules with higher-layer
   * content. A replacement with no rules removes the matching base section entirely.
   */
  REPLACE,

  /**
   * Combine base section rules and settings with higher-layer rules and settings.
   */
  MERGE
}
