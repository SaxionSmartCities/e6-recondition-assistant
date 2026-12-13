package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;

/** Persisted workflow snapshot and current state for a job. */
@Entity
@Table(name = "job_workflow_state")
public class JobWorkflowState {
  /** Identifier of the job. */
  @Id @Column(name = "job_id") private long jobId;
  /** Stored workflow snapshot. */
  @Column(nullable = false, updatable = false, columnDefinition = "text") private String snapshot;
  /** Current workflow lifecycle. */
  @Enumerated(EnumType.STRING) @Column(nullable = false) private WorkflowLifecycle lifecycle;
  /** Stored workflow cursor. */
  @Embedded private JobCursor cursor;

  protected JobWorkflowState() {}

  public JobWorkflowState(long jobId, String snapshot, WorkflowLifecycle lifecycle, WorkflowCursor cursor) {
    this.jobId = jobId;
    this.snapshot = snapshot;
    update(lifecycle, cursor);
  }

  public void update(WorkflowLifecycle lifecycle, WorkflowCursor cursor) {
    this.lifecycle = lifecycle;
    this.cursor = JobCursor.from(cursor);
  }

  public String getSnapshot() { return snapshot; }
  public WorkflowLifecycle getLifecycle() { return lifecycle; }
  public WorkflowCursor getCursor() {
    return cursor == null ? null : cursor.toCursor();
  }
  public JobCursor getJobCursor() { return cursor; }
  public void setCursor(JobCursor cursor) { this.cursor = cursor; }
}