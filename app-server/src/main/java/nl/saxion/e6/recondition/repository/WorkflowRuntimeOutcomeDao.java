package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.WorkflowRuntimeOutcome;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;

@ApplicationScoped
public class WorkflowRuntimeOutcomeDao {
  @Inject private EntityManager em;

  public List<WorkflowOutcome> findByEvent(long eventId) {
    return em.createQuery("select o from WorkflowRuntimeOutcome o where o.id.eventId = :event "
            + "order by o.id.occurrenceId, o.id.ruleId", WorkflowRuntimeOutcome.class)
        .setParameter("event", eventId).getResultList().stream().map(WorkflowRuntimeOutcome::toOutcome).toList();
  }

  public void append(long eventId, UUID jobId, WorkflowOutcome outcome) {
    em.persist(new WorkflowRuntimeOutcome(eventId, jobId, outcome));
  }
}