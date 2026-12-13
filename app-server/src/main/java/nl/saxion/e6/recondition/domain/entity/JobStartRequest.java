package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import nl.saxion.e6.recondition.domain.projection.JobStartRequestDetails;

/** Stored job start request and its associated job. */
@Entity
@Table(name = "job_start_request")
public class JobStartRequest {
  /** Composite request identifier. */
  @EmbeddedId private JobStartRequestId id;
  /** Organization owning the request. */
  @MapsId("organizationId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "organization_id", nullable = false)
  private Organization organization;
  /** User who initiated the request. */
  @MapsId("actorId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "actor_id", nullable = false)
  private User actor;
  /** Identifier of the requested device type. */
  @Column(name = "device_type_id", nullable = false) private long deviceTypeId;
  /** Identifier of the requested device. */
  @Column(name = "device_identifier", nullable = false, columnDefinition = "text") private String deviceIdentifier;
  /** Job associated with this request. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "job_id", nullable = false)
  private Job job;

  protected JobStartRequest() {}

  public Organization getOrganization() {
    return organization;
  }

  public User getActor() {
    return actor;
  }

  public Job getJob() {
    return job;
  }

  public JobStartRequestDetails toJobStartRequestDetails() {
    return new JobStartRequestDetails(deviceTypeId, deviceIdentifier, job.getId());
  }
}