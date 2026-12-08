package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

/**
 * Composite identifier of a job audit event.
 *
 * @param jobId identifier of the job
 * @param eventId identifier of the event
 */
@Embeddable
public record JobAuditId(
    @Column(name = "job_id") long jobId, @Column(name = "event_id") String eventId)
    implements Serializable {}