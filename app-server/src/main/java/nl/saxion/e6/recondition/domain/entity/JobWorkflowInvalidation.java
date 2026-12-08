package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;


@Entity
@Table(name = "job_workflow_invalidation")
public class JobWorkflowInvalidation {
  @EmbeddedId private JobWorkflowEventRuleId id;
  @Column(name = "job_id", nullable = false, updatable = false) private long jobId;

  protected JobWorkflowInvalidation() {}

  public JobWorkflowInvalidation(long eventId, long jobId, WorkflowCursor cursor) {
    id = new JobWorkflowEventRuleId(eventId, cursor.occurrenceId(), cursor.ruleId());
    this.jobId = jobId;
  }

  public WorkflowCursor toCursor() { return new WorkflowCursor(id.getOccurrenceId(), id.getRuleId()); }
}