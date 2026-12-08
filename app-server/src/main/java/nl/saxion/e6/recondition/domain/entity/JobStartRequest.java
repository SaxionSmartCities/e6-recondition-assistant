package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import nl.saxion.e6.recondition.domain.projection.JobStartRequestDetails;

/** Stored job start request and its associated job. */
@Entity
@Table(name = "job_start_request")
public class JobStartRequest {
  /** Composite request identifier. */
  @EmbeddedId private JobStartRequestId id;
  /** Identifier of the requested device type. */
  @Column(name = "device_type_id", nullable = false) private long deviceTypeId;
  /** Identifier of the requested device. */
  @Column(name = "device_identifier", nullable = false, columnDefinition = "text") private String deviceIdentifier;
  /** Identifier of the associated job. */
  @Column(name = "job_id", nullable = false) private long jobId;

  protected JobStartRequest() {}

  public JobStartRequestDetails toJobStartRequestDetails() {
    return new JobStartRequestDetails(deviceTypeId, deviceIdentifier, jobId);
  }
}