package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowEvent;
import nl.saxion.e6.recondition.domain.entity.StagedWorkflowEvidence;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceAssociation;

@ApplicationScoped
public class WorkflowEvidenceAssociationDao {
  @Inject EntityManager em;

  public StagedWorkflowEvidence lockEvidence(UUID id) {
    return em.find(StagedWorkflowEvidence.class, id, LockModeType.PESSIMISTIC_WRITE);
  }

  public boolean isAssociated(UUID id) {
    return em.find(WorkflowEvidenceAssociation.class, id) != null;
  }

  public void associate(StagedWorkflowEvidence evidence, UUID jobId, long eventId,
      EvidenceContext context, String occurrence, String rule, String disposition) {
    em.persist(new WorkflowEvidenceAssociation(evidence, em.getReference(Job.class, jobId),
        em.getReference(JobWorkflowEvent.class, eventId), context, occurrence, rule, disposition));
  }

  public List<WorkflowEvidenceAssociation> findByJob(UUID jobId) {
    return em.createQuery("select a from WorkflowEvidenceAssociation a join fetch a.evidence e "
            + "join fetch e.file join fetch e.actor join fetch a.event where a.job.id = :job "
            + "order by a.event.id, a.evidenceId", WorkflowEvidenceAssociation.class)
        .setParameter("job", jobId).getResultList();
  }
}