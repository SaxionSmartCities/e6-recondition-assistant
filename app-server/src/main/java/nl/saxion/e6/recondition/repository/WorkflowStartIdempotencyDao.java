package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.UUID;

@ApplicationScoped
public class WorkflowStartIdempotencyDao {
  @Inject private EntityManager em;

  public record Start(long deviceTypeId, String deviceIdentifier, UUID jobId) {}

  public boolean insert(long organizationId, long actorId, String token, long deviceTypeId,
      String deviceIdentifier, UUID jobId) {
    return em.createNativeQuery("insert into workflow_start_idempotency (organization_id, actor_id, token, device_type_id, device_identifier, job_id) values (:org, :actor, :token, :type, :identifier, :job) on conflict (organization_id, actor_id, token) do nothing")
        .setParameter("org", organizationId).setParameter("actor", actorId)
        .setParameter("token", token).setParameter("type", deviceTypeId)
        .setParameter("identifier", deviceIdentifier).setParameter("job", jobId).executeUpdate() != 0;
  }

  public Start find(long organizationId, long actorId, String token) {
    Object[] row = (Object[]) em.createNativeQuery("select device_type_id, device_identifier, job_id from workflow_start_idempotency where organization_id = :org and actor_id = :actor and token = :token")
        .setParameter("org", organizationId).setParameter("actor", actorId)
        .setParameter("token", token).getSingleResult();
    return new Start(((Number) row[0]).longValue(), (String) row[1], (UUID) row[2]);
  }
}