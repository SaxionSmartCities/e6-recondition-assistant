package nl.saxion.e6.recondition.domain;

/** Defines the action to take when a rule produces an unacceptable outcome. */
public enum UnacceptableOutcomeType {
  /** Stop normal processing and request review by a technician or supervisor. */
  ESCALATE,

  /** End reconditioning and route the device for safe recycling, when policy permits. */
  SCRAP,

  /** Perform a specified approved corrective action and repeat the check. */
  CORRECT_AND_RETEST,

  /** Pause processing until a specified external condition is met. */
  HOLD,

  /** End reconditioning without prescribing the device's subsequent disposition;
   *  the organization decides the subsequent disposition.
   */
  REJECT
}