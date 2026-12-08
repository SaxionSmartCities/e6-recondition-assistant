package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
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
  /** Occurrence identifier of the current cursor, if present. */
  @Column(name = "cursor_occurrence_id") private String cursorOccurrenceId;
  /** Rule identifier of the current cursor, if present. */
  @Column(name = "cursor_rule_id") private String cursorRuleId;

  protected JobWorkflowState() {}

  public JobWorkflowState(long jobId, String snapshot, WorkflowLifecycle lifecycle, WorkflowCursor cursor) {
    this.jobId = jobId;
    this.snapshot = snapshot;
    update(lifecycle, cursor);
  }

  public void update(WorkflowLifecycle lifecycle, WorkflowCursor cursor) {
    this.lifecycle = lifecycle;
    cursorOccurrenceId = cursor == null ? null : cursor.occurrenceId();
    cursorRuleId = cursor == null ? null : cursor.ruleId();
  }

  public String getSnapshot() { return snapshot; }
  public WorkflowLifecycle getLifecycle() { return lifecycle; }
  public WorkflowCursor getCursor() {
    return cursorOccurrenceId == null ? null : new WorkflowCursor(cursorOccurrenceId, cursorRuleId);
  }
}