package nl.saxion.e6.recondition.domain;

/** Determines how a family configuration's listed device types affect its applicability. */
public enum ApplicabilityModeType {
  /** Applies to all types in the family except those listed; an empty list excludes none. */
  ALL_EXCEPT,

  /** Applies only to listed types in the family; an empty list includes none. */
  ONLY_INCLUDED
}
