package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

/** Composite identifier connecting a workflow event to a rule occurrence. */
@Embeddable
public class JobWorkflowEventRuleId implements Serializable {
  /** Identifier of the workflow event. */
  @Column(name = "event_id") private long eventId;
  /** Identifier of the occurrence. */
  @Column(name = "occurrence_id") private String occurrenceId;
  /** Identifier of the rule. */
  @Column(name = "rule_id") private String ruleId;

  protected JobWorkflowEventRuleId() {}

  public JobWorkflowEventRuleId(long eventId, String occurrenceId, String ruleId) {
    this.eventId = eventId;
    this.occurrenceId = occurrenceId;
    this.ruleId = ruleId;
  }

  public String getOccurrenceId() { return occurrenceId; }
  public String getRuleId() { return ruleId; }

  @Override public boolean equals(Object other) {
    if (this == other) return true;
    if (!(other instanceof JobWorkflowEventRuleId id)) return false;
    return eventId == id.eventId && Objects.equals(occurrenceId, id.occurrenceId)
        && Objects.equals(ruleId, id.ruleId);
  }

  @Override public int hashCode() { return Objects.hash(eventId, occurrenceId, ruleId); }
}