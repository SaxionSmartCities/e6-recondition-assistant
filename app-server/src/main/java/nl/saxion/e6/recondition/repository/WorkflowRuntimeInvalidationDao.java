package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.WorkflowRuntimeInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;

@ApplicationScoped
public class WorkflowRuntimeInvalidationDao {
  @Inject private EntityManager em;

  public List<WorkflowCursor> findByEvent(long eventId) {
    return em.createQuery("select i from WorkflowRuntimeInvalidation i where i.id.eventId = :event "
            + "order by i.id.occurrenceId, i.id.ruleId", WorkflowRuntimeInvalidation.class)
        .setParameter("event", eventId).getResultList().stream().map(WorkflowRuntimeInvalidation::toCursor).toList();
  }

  public void append(long eventId, UUID jobId, WorkflowCursor cursor) {
    em.persist(new WorkflowRuntimeInvalidation(eventId, jobId, cursor));
  }
}