package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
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

  public void append(long eventId, UUID jobId, WorkflowCursor cursor) {
    em.persist(new JobWorkflowInvalidation(eventId, jobId, cursor));
  }
}