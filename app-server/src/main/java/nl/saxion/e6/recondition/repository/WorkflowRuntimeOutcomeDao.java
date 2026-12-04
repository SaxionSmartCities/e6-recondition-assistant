package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;

@ApplicationScoped
public class WorkflowRuntimeOutcomeDao {
  @Inject private EntityManager em;

  public List<WorkflowOutcome> findByEvent(long eventId) {
    List<?> rows = em.createNativeQuery("select occurrence_id, rule_id, answer from workflow_runtime_outcome where event_id = :event order by occurrence_id, rule_id")
        .setParameter("event", eventId).getResultList();
    return rows.stream().map(value -> {
      var row = (Object[]) value;
      return new WorkflowOutcome(new WorkflowCursor((String) row[0], (String) row[1]), WorkflowOutcome.Answer.valueOf((String) row[2]));
    }).toList();
  }

  public void append(long eventId, UUID jobId, WorkflowOutcome outcome) {
    em.createNativeQuery("insert into workflow_runtime_outcome (event_id, job_id, occurrence_id, rule_id, answer) values (:event, :job, :occurrence, :rule, :answer)")
        .setParameter("event", eventId).setParameter("job", jobId)
        .setParameter("occurrence", outcome.cursor().occurrenceId()).setParameter("rule", outcome.cursor().ruleId())
        .setParameter("answer", outcome.answer().name()).executeUpdate();
  }
}