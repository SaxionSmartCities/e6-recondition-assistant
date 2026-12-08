package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

/**
 * Composite identifier of a job start request.
 *
 * @param organizationId identifier of the organization
 * @param actorId identifier of the actor
 * @param token request token
 */
@Embeddable
public record JobStartRequestId(
    @Column(name = "organization_id") long organizationId,
    @Column(name = "actor_id") long actorId,
    @Column(name = "token", length = 128) String token) implements Serializable {}