package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceWaiver;

@ApplicationScoped
public class WorkflowEvidenceWaiverDao {
  @Inject EntityManager em;
  public void persist(WorkflowEvidenceWaiver waiver) { em.persist(waiver); }
  public boolean existsForRequirement(long requirementId) {
    return !em.createQuery("select w.id from WorkflowEvidenceWaiver w where w.requirement.id = :id", Long.class)
        .setParameter("id", requirementId).setMaxResults(1).getResultList().isEmpty();
  }
  public List<WorkflowEvidenceWaiver> findByRequirement(long requirementId) {
    return em.createQuery("select w from WorkflowEvidenceWaiver w where w.requirement.id = :id order by w.id", WorkflowEvidenceWaiver.class)
        .setParameter("id", requirementId).getResultList();
  }
}