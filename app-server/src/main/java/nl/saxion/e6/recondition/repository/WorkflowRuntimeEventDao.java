package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class WorkflowRuntimeEventDao {
  @Inject private EntityManager em;

  public record Event(long id, String type) {}

  public List<Event> findByJob(UUID jobId) {
    List<?> rows = em.createNativeQuery("select id, event_type from workflow_runtime_event where job_id = :job order by id")
        .setParameter("job", jobId).getResultList();
    return rows.stream().map(value -> {
      var row = (Object[]) value;
      return new Event(((Number) row[0]).longValue(), (String) row[1]);
    }).toList();
  }

  public long append(UUID jobId, String type) {
    Number id = (Number) em.createNativeQuery("insert into workflow_runtime_event (job_id, event_type) values (:job, :type) returning id")
        .setParameter("job", jobId).setParameter("type", type).getSingleResult();
    return id.longValue();
  }
}