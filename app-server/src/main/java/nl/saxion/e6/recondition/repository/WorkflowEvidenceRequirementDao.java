package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowEvent;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceRequirement;

@ApplicationScoped
public class WorkflowEvidenceRequirementDao {
  @Inject EntityManager em;
  public void persist(WorkflowEvidenceRequirement requirement) { em.persist(requirement); }
  public void create(UUID jobId, long eventId, EvidenceContext context, String occurrence, String rule, String disposition) {
    persist(new WorkflowEvidenceRequirement(em.getReference(Job.class, jobId),
        em.getReference(JobWorkflowEvent.class, eventId), context, occurrence, rule, disposition));
  }
  public WorkflowEvidenceRequirement find(long id) { return em.find(WorkflowEvidenceRequirement.class, id); }
  public List<WorkflowEvidenceRequirement> findByJob(UUID jobId) {
    return em.createQuery("select r from WorkflowEvidenceRequirement r where r.job.id = :job order by r.event.id, r.id", WorkflowEvidenceRequirement.class)
        .setParameter("job", jobId).getResultList();
  }

  public List<WorkflowEvidenceRequirement> findOutstandingByJob(UUID jobId) {
    return em.createQuery("select r from WorkflowEvidenceRequirement r where r.job.id = :job "
            + "and not exists (select w.id from WorkflowEvidenceWaiver w where w.requirement = r) "
            + "and not exists (select a.evidenceId from WorkflowEvidenceAssociation a "
            + "where a.job = r.job and a.event = r.event and a.context = r.context "
            + "and (a.occurrenceId = r.occurrenceId or (a.occurrenceId is null and r.occurrenceId is null)) "
            + "and (a.ruleId = r.ruleId or (a.ruleId is null and r.ruleId is null)) "
            + "and (a.disposition = r.disposition or (a.disposition is null and r.disposition is null))) "
            + "order by r.event.id, r.id", WorkflowEvidenceRequirement.class)
        .setParameter("job", jobId).getResultList();
  }
}