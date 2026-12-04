package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;

@ApplicationScoped
public class WorkflowRuntimeInvalidationDao {
  @Inject private EntityManager em;

  public List<WorkflowCursor> findByEvent(long eventId) {
    List<?> rows = em.createNativeQuery("select occurrence_id, rule_id from workflow_runtime_invalidation where event_id = :event order by occurrence_id, rule_id")
        .setParameter("event", eventId).getResultList();
    return rows.stream().map(value -> {
      var row = (Object[]) value;
      return new WorkflowCursor((String) row[0], (String) row[1]);
    }).toList();
  }

  public void append(long eventId, UUID jobId, WorkflowCursor cursor) {
    em.createNativeQuery("insert into workflow_runtime_invalidation (event_id, job_id, occurrence_id, rule_id) values (:event, :job, :occurrence, :rule)")
        .setParameter("event", eventId).setParameter("job", jobId)
        .setParameter("occurrence", cursor.occurrenceId()).setParameter("rule", cursor.ruleId()).executeUpdate();
  }
}