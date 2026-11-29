package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
public record JobAuditId(
    @Column(name = "job_id") String jobId, @Column(name = "event_id") String eventId)
    implements Serializable {}