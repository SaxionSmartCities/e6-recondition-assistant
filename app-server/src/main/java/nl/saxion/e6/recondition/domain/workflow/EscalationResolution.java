package nl.saxion.e6.recondition.domain.workflow;

/**
 * Decision payload submitted by a supervisor to resolve an escalated or locked job.
 *
 * @param supervisorId ID of the supervisor resolving the escalation
 * @param decision The resolution decision (UNLOCK_AND_PROCEED, RETRY_STEP, SCRAP_DEVICE)
 * @param justificationText Mandatory justification or reasoning for the decision
 */
public record EscalationResolution(
    Long supervisorId,
    String decision,
    String justificationText,
    String operatorInstructions) {
  public EscalationResolution(Long supervisorId, String decision, String justificationText) {
    this(supervisorId, decision, justificationText, null);
  }
}
