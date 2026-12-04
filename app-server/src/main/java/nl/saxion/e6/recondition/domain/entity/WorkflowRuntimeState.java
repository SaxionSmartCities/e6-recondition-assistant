package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;

@Entity
@Table(name = "workflow_runtime_state")
public class WorkflowRuntimeState {
  @Id @Column(name = "job_id") private UUID jobId;
  @Column(nullable = false, updatable = false, columnDefinition = "text") private String snapshot;
  @Enumerated(EnumType.STRING) @Column(nullable = false) private WorkflowLifecycle lifecycle;
  @Column(name = "cursor_occurrence_id") private String cursorOccurrenceId;
  @Column(name = "cursor_rule_id") private String cursorRuleId;

  protected WorkflowRuntimeState() {}

  public WorkflowRuntimeState(UUID jobId, String snapshot, WorkflowLifecycle lifecycle, WorkflowCursor cursor) {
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