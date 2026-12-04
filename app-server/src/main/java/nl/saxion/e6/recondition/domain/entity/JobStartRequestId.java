package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
public record JobStartRequestId(
    @Column(name = "organization_id") long organizationId,
    @Column(name = "actor_id") long actorId,
    @Column(name = "token", length = 128) String token) implements Serializable {}