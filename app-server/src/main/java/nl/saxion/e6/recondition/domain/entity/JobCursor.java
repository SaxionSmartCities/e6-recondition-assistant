package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;

/** Embedded representation of a workflow cursor for job entities. */
@Embeddable
public class JobCursor implements Serializable {

  @Column(name = "cursor_occurrence_id")
  private String occurrenceId;

  @Column(name = "cursor_rule_id")
  private String ruleId;

  protected JobCursor() {}

  public JobCursor(String occurrenceId, String ruleId) {
    this.occurrenceId = occurrenceId;
    this.ruleId = ruleId;
  }

  public static JobCursor from(WorkflowCursor cursor) {
    return cursor == null ? null : new JobCursor(cursor.occurrenceId(), cursor.ruleId());
  }

  public WorkflowCursor toCursor() {
    return occurrenceId == null || ruleId == null ? null : new WorkflowCursor(occurrenceId, ruleId);
  }

  public String getOccurrenceId() {
    return occurrenceId;
  }

  public void setOccurrenceId(String occurrenceId) {
    this.occurrenceId = occurrenceId;
  }

  public String getRuleId() {
    return ruleId;
  }

  public void setRuleId(String ruleId) {
    this.ruleId = ruleId;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof JobCursor that)) {
      return false;
    }
    return Objects.equals(occurrenceId, that.occurrenceId) && Objects.equals(ruleId, that.ruleId);
  }

  @Override
  public int hashCode() {
    return Objects.hash(occurrenceId, ruleId);
  }

  @Override
  public String toString() {
    return "JobCursor[occurrenceId=" + occurrenceId + ", ruleId=" + ruleId + "]";
  }
}
