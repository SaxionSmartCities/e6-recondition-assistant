package nl.saxion.e6.recondition.domain;

/** Defines when a rule requires a photo. */
public enum PhotoRequiredType {
  /** A photo is always required. */
  YES,

  /** This rule does not require a photo (but the operator is free to do so). */
  NO,

  /** A photo is required only when the rule produces an unacceptable outcome. */
  ON_UNACCEPTABLE_OUTCOME
}