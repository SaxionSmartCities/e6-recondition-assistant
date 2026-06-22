package nl.saxion.e6.recondition.domain;

/**
 * Represents the action or event performed on a configuration version, triggering an audit entry.
 *
 * <p>Relationship to {@link ConfigVersionStateType}:
 * This enum represents the <b>Transition/Action</b> (the "how it got there").
 * It describes the verb performed by a user rather than the noun of the current state.
 *
 * <table>
 *   <caption>Lifecycle Mapping</caption>
 *   <tr><th>Action Performed (ChangeLogActionType)</th><th>Resulting State (VersionStateType)</th></tr>
 *   <tr><td>CREATE</td><td>DRAFT</td></tr>
 *   <tr><td>SUBMIT</td><td>PENDING_APPROVAL</td></tr>
 *   <tr><td>APPROVE</td><td>APPROVED</td></tr>
 *   <tr><td>PUBLISH</td><td>PUBLISHED</td></tr>
 *   <tr><td>RETIRE</td><td>RETIRED</td></tr>
 *   <tr><td>UPDATE</td><td>(No change)</td></tr>
 * </table>
 */
public enum ConfigChangeActionType {
  /** Initial creation of the version record. */
  CREATE,

  /** Moving the version into the approval workflow. */
  SUBMIT,

  /** Successful review by an authorized user. */
  APPROVE,

  /** Making the version live for consumption. */
  PUBLISH,

  /** Deactivating the version. */
  RETIRE,

  /** Changing non-status fields (like change_summary) while keeping the same state. */
  UPDATE
}
