package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Persisted step within a job. */
@Entity
@Table(name = "job_step")
public class JobStep {
  /** Generated step identifier. */
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  /** Identifier of the job. */
  @Column(name = "job_id", nullable = false, updatable = false) private long jobId;
  /** Key identifying the step. */
  @Column(name = "step_key", nullable = false, updatable = false) private String stepKey;
  /** Position of the step. */
  @Column(nullable = false, updatable = false) private int position;
  /** Stored step state. */
  @Column(columnDefinition = "text") private String state;

  protected JobStep() {}
  public JobStep(long jobId, String stepKey, int position, String state) {
    this.jobId = jobId; this.stepKey = stepKey; this.position = position; this.state = state;
  }
  public Long getId() { return id; }
  public long getJobId() { return jobId; }
  public String getStepKey() { return stepKey; }
  public int getPosition() { return position; }
  public String getState() { return state; }
  public void setState(String state) { this.state = state; }
}