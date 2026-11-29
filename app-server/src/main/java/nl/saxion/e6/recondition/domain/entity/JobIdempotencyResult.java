package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "job_idempotency_result")
public class JobIdempotencyResult {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  @Column(name = "job_id", nullable = false) private UUID jobId;
  @Column(name = "idempotency_key", nullable = false) private String idempotencyKey;
  @Column(name = "request_fingerprint", nullable = false) private String requestFingerprint;
  @Column(nullable = false, columnDefinition = "text") private String response;

  protected JobIdempotencyResult() {}
  public JobIdempotencyResult(UUID jobId, String idempotencyKey, String requestFingerprint, String response) {
    this.jobId = jobId; this.idempotencyKey = idempotencyKey; this.requestFingerprint = requestFingerprint; this.response = response;
  }
  public Long getId() { return id; }
  public UUID getJobId() { return jobId; }
  public String getIdempotencyKey() { return idempotencyKey; }
  public String getRequestFingerprint() { return requestFingerprint; }
  public String getResponse() { return response; }
}