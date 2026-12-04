package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import nl.saxion.e6.recondition.domain.entity.JobStartRequest;
import nl.saxion.e6.recondition.domain.projection.JobStartRequestDetails;

import java.util.UUID;

@ApplicationScoped
public class JobStartRequestDao {
  @Inject private EntityManager em;

  public boolean insert(long organizationId, long actorId, String token, long deviceTypeId,
      String deviceIdentifier, UUID jobId) {
    return em.createNativeQuery("insert into job_start_request (organization_id, actor_id, token, device_type_id, device_identifier, job_id) values (:org, :actor, :token, :type, :identifier, :job) on conflict (organization_id, actor_id, token) do nothing")
        .setParameter("org", organizationId).setParameter("actor", actorId)
        .setParameter("token", token).setParameter("type", deviceTypeId)
        .setParameter("identifier", deviceIdentifier).setParameter("job", jobId).executeUpdate() != 0;
  }

  public JobStartRequestDetails find(long organizationId, long actorId, String token) {
    return em.createQuery("select r from JobStartRequest r where r.id.organizationId = :org and r.id.actorId = :actor and r.id.token = :token", JobStartRequest.class)
        .setParameter("org", organizationId).setParameter("actor", actorId)
        .setParameter("token", token).getSingleResult().toJobStartRequestDetails();
  }
}