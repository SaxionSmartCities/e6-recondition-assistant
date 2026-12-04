package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class JobWorkflowEventRuleId implements Serializable {
  @Column(name = "event_id") private long eventId;
  @Column(name = "occurrence_id") private String occurrenceId;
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