package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowEvent;
import nl.saxion.e6.recondition.domain.projection.WorkflowRuntimeEventSummary;

@ApplicationScoped
public class JobWorkflowEventDao {
  @Inject private EntityManager em;

  public List<WorkflowRuntimeEventSummary> findByJob(UUID jobId) {
    return em.createQuery("select new nl.saxion.e6.recondition.domain.projection.WorkflowRuntimeEventSummary(e.id, e.eventType, "
            + "e.decision, e.priority, e.cursorOccurrenceId, e.cursorRuleId, e.actorIssuer, e.actorSubject, e.justification) "
            + "from JobWorkflowEvent e where e.jobId = :job order by e.id", WorkflowRuntimeEventSummary.class)
        .setParameter("job", jobId).getResultList();
  }

  public long append(UUID jobId, String type) {
    var event = new JobWorkflowEvent(jobId, type);
    em.persist(event);
    return event.getId();
  }

  public long appendCommand(UUID jobId, String type, String occurrence, String rule) {
    var event = new JobWorkflowEvent(jobId, type, occurrence, rule);
    em.persist(event);
    return event.getId();
  }

  public long appendReview(UUID jobId, String decision, String priority, String occurrence, String rule,
      String issuer, String subject, String justification) {
    var event = new JobWorkflowEvent(jobId, decision, priority, occurrence, rule, issuer, subject, justification);
    em.persist(event);
    return event.getId();
  }
}