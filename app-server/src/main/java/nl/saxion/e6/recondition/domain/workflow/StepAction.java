package nl.saxion.e6.recondition.domain.workflow;

import nl.saxion.e6.recondition.domain.JobStatus;

import java.util.List;

/**
 * Action instruction returned to the frontend to steer the reconditioning process.
 *
 * @param jobId Unique identifier of the job
 * @param stepKey Step identifier (e.g., initial-evidence, safety-gate, visual-inspection)
 * @param displayName Human-readable step title
 * @param instructionText Detailed operator instruction
 * @param stepType Type of step (e.g., PHOTO, CHECKLIST, QUESTION_YES_NO, MULTI_CHOICE, ACTION_CONFIRM)
 * @param required Whether completing this step is required to proceed
 * @param photoRequired Whether photo evidence is mandatory for this step
 * @param rules List of rule prompts or questions to answer
 * @param status Current job status
 * @param completionMessage Optional message if the step or job has completed
 * @param actionRevision Workflow-generated identity of this action instance
 */
public record StepAction(
    String jobId,
    String stepKey,
    String displayName,
    String instructionText,
    String stepType,
    boolean required,
    boolean photoRequired,
    List<StepRulePrompt> rules,
    JobStatus status,
    String completionMessage,
    long actionRevision,
    String currentSectionKey,
    String currentSection,
    EscalationResolution reviewHandoff) {
  public StepAction(
      String jobId, String stepKey, String displayName, String instructionText, String stepType,
      boolean required, boolean photoRequired, List<StepRulePrompt> rules, JobStatus status,
      String completionMessage, long actionRevision, String currentSectionKey, String currentSection) {
    this(jobId, stepKey, displayName, instructionText, stepType, required, photoRequired, rules,
        status, completionMessage, actionRevision, currentSectionKey, currentSection, null);
  }
  public StepAction(
      String jobId, String stepKey, String displayName, String instructionText, String stepType,
      boolean required, boolean photoRequired, List<StepRulePrompt> rules, JobStatus status,
      String completionMessage, long actionRevision) {
    this(jobId, stepKey, displayName, instructionText, stepType, required, photoRequired, rules,
        status, completionMessage, actionRevision, null, null);
  }
  public StepAction(
      String jobId, String stepKey, String displayName, String instructionText, String stepType,
      boolean required, boolean photoRequired, List<StepRulePrompt> rules, JobStatus status,
      String completionMessage) {
    this(jobId, stepKey, displayName, instructionText, stepType, required, photoRequired, rules,
        status, completionMessage, 0L);
  }
}
