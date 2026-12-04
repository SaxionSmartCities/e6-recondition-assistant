package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;

@Entity
@Table(name = "job_workflow_rule_answer")
public class JobWorkflowRuleAnswer {
  @EmbeddedId private JobWorkflowEventRuleId id;
  @Column(name = "job_id", nullable = false, updatable = false) private UUID jobId;
  @Enumerated(EnumType.STRING) @Column(nullable = false, updatable = false) private WorkflowOutcome.Answer answer;

  protected JobWorkflowRuleAnswer() {}

  public JobWorkflowRuleAnswer(long eventId, UUID jobId, WorkflowOutcome outcome) {
    id = new JobWorkflowEventRuleId(eventId, outcome.cursor().occurrenceId(), outcome.cursor().ruleId());
    this.jobId = jobId;
    answer = outcome.answer();
  }

  public WorkflowOutcome toOutcome() {
    return new WorkflowOutcome(new WorkflowCursor(id.getOccurrenceId(), id.getRuleId()), answer);
  }
}