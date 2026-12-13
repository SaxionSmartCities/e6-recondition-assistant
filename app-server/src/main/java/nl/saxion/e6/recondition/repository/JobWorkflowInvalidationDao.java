package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;

@ApplicationScoped
public class JobWorkflowInvalidationDao {
  @Inject private EntityManager em;

  public List<WorkflowCursor> findByEvent(long eventId) {
    return em.createQuery("select i from JobWorkflowInvalidation i where i.id.eventId = :event "
            + "order by i.id.occurrenceId, i.id.ruleId", JobWorkflowInvalidation.class)
        .setParameter("event", eventId).getResultList().stream().map(JobWorkflowInvalidation::toCursor).toList();
  }

  public void append(long eventId, long jobId, WorkflowCursor cursor) {
    append(eventId, em.getReference(Job.class, jobId), cursor);
  }

  public void append(long eventId, Job job, WorkflowCursor cursor) {
    em.persist(new JobWorkflowInvalidation(eventId, job, cursor));
  }
}