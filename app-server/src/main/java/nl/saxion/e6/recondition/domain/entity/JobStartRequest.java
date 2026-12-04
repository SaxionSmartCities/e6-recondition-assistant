package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.projection.JobStartRequestDetails;

@Entity
@Table(name = "job_start_request")
public class JobStartRequest {
  @EmbeddedId private JobStartRequestId id;
  @Column(name = "device_type_id", nullable = false) private long deviceTypeId;
  @Column(name = "device_identifier", nullable = false, columnDefinition = "text") private String deviceIdentifier;
  @Column(name = "job_id", nullable = false) private UUID jobId;

  protected JobStartRequest() {}

  public JobStartRequestDetails toJobStartRequestDetails() {
    return new JobStartRequestDetails(deviceTypeId, deviceIdentifier, jobId);
  }
}