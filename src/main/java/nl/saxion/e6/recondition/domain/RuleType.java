package nl.saxion.e6.recondition.domain;

/**
 * Defines the type of business rule.
 */
public enum RuleType {
  /** A mandatory observation-only check performed at the beginning of a workflow. */
  SAFETY_GATE,

  /** A check that guides the operator through specific parts of a device. */
  INSPECTION_POINT,

  /** A corrective action that can be performed during reconditioning. */
  APPROVED_ACTION
}
