package nl.saxion.e6.recondition.domain.projection;

import java.io.Serial;
import java.time.Instant;

/**
 * Domain model representing an escalated job requiring supervisor review.
 */
public class EscalationSummary extends JobSummary {

  @Serial
  private static final long serialVersionUID = 1L;

  private String escalationReason;
  private Instant escalatedAt;
  private String failedRuleId;
  private String severity;
  private String evidencePhotoUrl;

  /**
   * Default constructor.
   */
  public EscalationSummary() {
    super();
  }

  /**
   * Constructs an EscalationSummary by copying fields from a JobSummary.
   *
   * @param job the source JobSummary to copy from
   */
  public EscalationSummary(JobSummary job) {
    if (job != null) {
      this.jobId = job.jobId;
      this.executionStatus = job.executionStatus;
      this.startTime = job.startTime;
      this.executeTime = job.executeTime;
      this.closeTime = job.closeTime;
      this.jobStatus = job.jobStatus;
      this.deviceId = job.deviceId;
      this.deviceTypeId = job.deviceTypeId;
      this.deviceFamily = job.deviceFamily;
      this.assignedOperatorId = job.assignedOperatorId;
      this.organizationId = job.organizationId;
      this.currentSectionKey = job.currentSectionKey;
      this.currentSection = job.currentSection;
    }
  }

  public String getEscalationReason() {
    return escalationReason;
  }

  public void setEscalationReason(String escalationReason) {
    this.escalationReason = escalationReason;
  }

  public Instant getEscalatedAt() {
    return escalatedAt;
  }

  public void setEscalatedAt(Instant escalatedAt) {
    this.escalatedAt = escalatedAt;
  }

  public String getFailedRuleId() {
    return failedRuleId;
  }

  public void setFailedRuleId(String failedRuleId) {
    this.failedRuleId = failedRuleId;
  }

  public String getSeverity() {
    return severity;
  }

  public void setSeverity(String severity) {
    this.severity = severity;
  }

  public String getEvidencePhotoUrl() {
    return evidencePhotoUrl;
  }

  public void setEvidencePhotoUrl(String evidencePhotoUrl) {
    this.evidencePhotoUrl = evidencePhotoUrl;
  }

  @Override
  public String toString() {
    return "EscalationSummary{"
        + "jobId='" + getJobId() + '\''
        + ", status=" + getJobStatus()
        + ", failedRuleId='" + failedRuleId + '\''
        + '}';
  }
}
