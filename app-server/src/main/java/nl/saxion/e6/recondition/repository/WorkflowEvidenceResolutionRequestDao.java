package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class WorkflowEvidenceResolutionRequestDao {
  @Inject EntityManager em;

  public record Request(long actorId, long requirementId, long revision, UUID evidenceId, String reason) {}

  public Request find(UUID jobId, String token) {
    List<?> rows = em.createNativeQuery("select actor_id, requirement_id, expected_revision, evidence_id, reason "
        + "from workflow_evidence_resolution_request where job_id = :job and token = :token")
        .setParameter("job", jobId).setParameter("token", token).getResultList();
    if (rows.isEmpty()) return null;
    Object[] row = (Object[]) rows.getFirst();
    return new Request(((Number) row[0]).longValue(), ((Number) row[1]).longValue(),
        ((Number) row[2]).longValue(), (UUID) row[3], (String) row[4]);
  }

  public void insert(UUID jobId, String token, Request request) {
    em.createNativeQuery("insert into workflow_evidence_resolution_request "
        + "(job_id, token, actor_id, requirement_id, expected_revision, evidence_id, reason) "
        + "values (:job, :token, :actor, :requirement, :revision, :evidence, :reason)")
        .setParameter("job", jobId).setParameter("token", token).setParameter("actor", request.actorId())
        .setParameter("requirement", request.requirementId()).setParameter("revision", request.revision())
        .setParameter("evidence", request.evidenceId()).setParameter("reason", request.reason()).executeUpdate();
  }
}