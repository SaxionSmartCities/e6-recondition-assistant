package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/** Stored result associated with a job request's idempotency key. */
@Entity
@Immutable
@Table(name = "job_idempotency_result")
public class JobIdempotencyResult {
  /** Generated result identifier. */
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  /** Identifier of the job. */
  @Column(name = "job_id", nullable = false) private long jobId;
  /** Key associated with the request. */
  @Column(name = "idempotency_key", nullable = false) private String idempotencyKey;
  /** Fingerprint of the request. */
  @Column(name = "request_fingerprint", nullable = false) private String requestFingerprint;
  /** Stored response. */
  @Column(nullable = false, columnDefinition = "text") private String response;

  protected JobIdempotencyResult() {}
  public JobIdempotencyResult(long jobId, String idempotencyKey, String requestFingerprint, String response) {
    this.jobId = jobId; this.idempotencyKey = idempotencyKey; this.requestFingerprint = requestFingerprint; this.response = response;
  }
  public Long getId() { return id; }
  public long getJobId() { return jobId; }
  public String getIdempotencyKey() { return idempotencyKey; }
  public String getRequestFingerprint() { return requestFingerprint; }
  public String getResponse() { return response; }
}