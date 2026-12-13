package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;

/** Rule occurrence invalidation associated with a job workflow event. */
@Entity
@Table(name = "job_workflow_invalidation")
public class JobWorkflowInvalidation {
  /** Composite event and rule occurrence identifier. */
  @EmbeddedId private JobWorkflowEventRuleId id;
  /** Job associated with this invalidation. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "job_id", nullable = false, updatable = false)
  private Job job;

  protected JobWorkflowInvalidation() {}

  public JobWorkflowInvalidation(long eventId, Job job, WorkflowCursor cursor) {
    id = new JobWorkflowEventRuleId(eventId, cursor.occurrenceId(), cursor.ruleId());
    this.job = job;
  }

  public JobWorkflowEventRuleId getId() { return id; }
  public Job getJob() { return job; }

  public WorkflowCursor toCursor() { return new WorkflowCursor(id.getOccurrenceId(), id.getRuleId()); }
}