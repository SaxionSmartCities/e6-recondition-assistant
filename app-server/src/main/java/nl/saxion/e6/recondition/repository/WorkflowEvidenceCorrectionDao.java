package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceAssociation;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceCorrection;

@ApplicationScoped
public class WorkflowEvidenceCorrectionDao {
  @Inject EntityManager em;

  public void persist(WorkflowEvidenceCorrection correction) { em.persist(correction); }

  public WorkflowEvidenceAssociation findOriginal(long jobId, UUID evidenceId) {
    var rows = em.createQuery("select a from WorkflowEvidenceAssociation a where a.job.id = :job and a.evidenceId = :id "
            + "and not exists (select c.id from WorkflowEvidenceCorrection c where c.replacement = a)", WorkflowEvidenceAssociation.class)
        .setParameter("job", jobId).setParameter("id", evidenceId).getResultList();
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public WorkflowEvidenceAssociation findAssociation(UUID evidenceId) {
    return em.find(WorkflowEvidenceAssociation.class, evidenceId);
  }

  public record Request(long actorId, long revision, UUID original, UUID current, UUID replacement, String reason) {}

  public Request findRequest(long jobId, String token) {
    var rows = em.createNativeQuery("select actor_id, expected_revision, original_evidence_id, current_evidence_id, replacement_evidence_id, reason "
            + "from workflow_evidence_correction_request where job_id = :job and token = :token")
        .setParameter("job", jobId).setParameter("token", token).getResultList();
    if (rows.isEmpty()) return null;
    Object[] row = (Object[]) rows.getFirst();
    return new Request(((Number) row[0]).longValue(), ((Number) row[1]).longValue(),
        (UUID) row[2], (UUID) row[3], (UUID) row[4], (String) row[5]);
  }

  public void insertRequest(long jobId, String token, Request request) {
    em.createNativeQuery("insert into workflow_evidence_correction_request "
            + "(job_id, token, actor_id, expected_revision, original_evidence_id, current_evidence_id, replacement_evidence_id, reason) "
            + "values (:job, :token, :actor, :revision, :original, :current, :replacement, :reason)")
        .setParameter("job", jobId).setParameter("token", token).setParameter("actor", request.actorId())
        .setParameter("revision", request.revision()).setParameter("original", request.original())
        .setParameter("current", request.current()).setParameter("replacement", request.replacement())
        .setParameter("reason", request.reason()).executeUpdate();
  }

  public List<WorkflowEvidenceCorrection> findByOriginal(UUID evidenceId) {
    return em.createQuery("select c from WorkflowEvidenceCorrection c where c.original.evidenceId = :id order by c.id", WorkflowEvidenceCorrection.class)
        .setParameter("id", evidenceId).getResultList();
  }

  public List<WorkflowEvidenceCorrection> findByJob(long jobId) {
    return em.createQuery("select c from WorkflowEvidenceCorrection c where c.original.job.id = :job order by c.id", WorkflowEvidenceCorrection.class)
        .setParameter("job", jobId).getResultList();
  }

  public WorkflowEvidenceAssociation findCurrentDesignation(UUID evidenceId) {
    var current = em.createQuery("select c.replacement from WorkflowEvidenceCorrection c where c.original.evidenceId = :id "
            + "and not exists (select next.id from WorkflowEvidenceCorrection next where next.previous = c)", WorkflowEvidenceAssociation.class)
        .setParameter("id", evidenceId).getResultList();
    return current.isEmpty() ? em.find(WorkflowEvidenceAssociation.class, evidenceId) : current.getFirst();
  }
}