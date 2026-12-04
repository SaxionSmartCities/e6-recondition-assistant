package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.WorkflowRuntimeEvent;
import nl.saxion.e6.recondition.domain.projection.WorkflowRuntimeEventSummary;

@ApplicationScoped
public class WorkflowRuntimeEventDao {
  @Inject private EntityManager em;

  public List<WorkflowRuntimeEventSummary> findByJob(UUID jobId) {
    return em.createQuery("select new nl.saxion.e6.recondition.domain.projection.WorkflowRuntimeEventSummary(e.id, e.eventType) "
            + "from WorkflowRuntimeEvent e where e.jobId = :job order by e.id", WorkflowRuntimeEventSummary.class)
        .setParameter("job", jobId).getResultList();
  }

  public long append(UUID jobId, String type) {
    var event = new WorkflowRuntimeEvent(jobId, type);
    em.persist(event);
    return event.getId();
  }
}