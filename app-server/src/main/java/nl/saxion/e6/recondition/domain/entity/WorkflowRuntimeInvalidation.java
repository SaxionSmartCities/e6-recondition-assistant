package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;

@Entity
@Table(name = "workflow_runtime_invalidation")
public class WorkflowRuntimeInvalidation {
  @EmbeddedId private WorkflowRuntimeEntryId id;
  @Column(name = "job_id", nullable = false, updatable = false) private UUID jobId;

  protected WorkflowRuntimeInvalidation() {}

  public WorkflowRuntimeInvalidation(long eventId, UUID jobId, WorkflowCursor cursor) {
    id = new WorkflowRuntimeEntryId(eventId, cursor.occurrenceId(), cursor.ruleId());
    this.jobId = jobId;
  }

  public WorkflowCursor toCursor() { return new WorkflowCursor(id.getOccurrenceId(), id.getRuleId()); }
}