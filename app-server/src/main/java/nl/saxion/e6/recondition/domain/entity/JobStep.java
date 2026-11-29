package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "job_step")
public class JobStep {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  @Column(name = "job_id", nullable = false, updatable = false) private UUID jobId;
  @Column(name = "step_key", nullable = false, updatable = false) private String stepKey;
  @Column(nullable = false, updatable = false) private int position;
  @Column(columnDefinition = "text") private String state;

  protected JobStep() {}
  public JobStep(UUID jobId, String stepKey, int position, String state) {
    this.jobId = jobId; this.stepKey = stepKey; this.position = position; this.state = state;
  }
  public Long getId() { return id; }
  public UUID getJobId() { return jobId; }
  public String getStepKey() { return stepKey; }
  public int getPosition() { return position; }
  public String getState() { return state; }
  public void setState(String state) { this.state = state; }
}