package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;

/** Answer to a rule occurrence associated with a job workflow event. */
@Entity
@Table(name = "job_workflow_rule_answer")
public class JobWorkflowRuleAnswer {
  /** Composite event and rule occurrence identifier. */
  @EmbeddedId private JobWorkflowEventRuleId id;
  /** Identifier of the job. */
  @Column(name = "job_id", nullable = false, updatable = false) private long jobId;
  /** Recorded rule answer. */
  @Enumerated(EnumType.STRING) @Column(nullable = false, updatable = false) private WorkflowOutcome.Answer answer;

  protected JobWorkflowRuleAnswer() {}

  public JobWorkflowRuleAnswer(long eventId, long jobId, WorkflowOutcome outcome) {
    id = new JobWorkflowEventRuleId(eventId, outcome.cursor().occurrenceId(), outcome.cursor().ruleId());
    this.jobId = jobId;
    answer = outcome.answer();
  }

  public WorkflowOutcome toOutcome() {
    return new WorkflowOutcome(new WorkflowCursor(id.getOccurrenceId(), id.getRuleId()), answer);
  }
}