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
            + "e.decision, e.priority, e.cursorOccurrenceId, e.cursorRuleId, e.actorIssuer, e.actorSubject, e.justification, "
            + "e.outstandingDispositionEvidence, e.resolvedDisposition) "
            + "from JobWorkflowEvent e where e.jobId = :job order by e.id", WorkflowRuntimeEventSummary.class)
        .setParameter("job", jobId).getResultList();
  }

  public long append(UUID jobId, String type) {
    var event = new JobWorkflowEvent(jobId, type);
    em.persist(event);
    return event.getId();
  }

  public long appendPendingAnswer(UUID jobId) {
    var event = new JobWorkflowEvent(jobId, "ANSWER");
    event.setOutstandingDispositionEvidence(true);
    em.persist(event);
    return event.getId();
  }

  public long appendResolution(UUID jobId, String occurrence, String rule, String disposition) {
    var event = new JobWorkflowEvent(jobId, "EVIDENCE_RESOLVED", occurrence, rule);
    event.setResolvedDisposition(disposition);
    em.persist(event);
    return event.getId();
  }

  public long appendCommand(UUID jobId, String type, String occurrence, String rule) {
    var event = new JobWorkflowEvent(jobId, type, occurrence, rule);
    em.persist(event);
    return event.getId();
  }

  public long appendTermination(UUID jobId, String occurrence, String rule, String issuer, String subject,
      String justification) {
    return ((Number) em.createNativeQuery("INSERT INTO job_workflow_event "
            + "(job_id, event_type, cursor_occurrence_id, cursor_rule_id, actor_issuer, actor_subject, justification) "
            + "VALUES (:job, 'TERMINATE', :occurrence, :rule, :issuer, :subject, :justification) RETURNING id")
        .setParameter("job", jobId).setParameter("occurrence", occurrence).setParameter("rule", rule)
        .setParameter("issuer", issuer).setParameter("subject", subject).setParameter("justification", justification)
        .getSingleResult()).longValue();
  }

  public long appendRepairDecision(UUID jobId, String decision, String occurrence, String rule,
      String issuer, String subject, String justification, boolean outstanding) {
    return ((Number) em.createNativeQuery("INSERT INTO job_workflow_event "
            + "(job_id, event_type, decision, cursor_occurrence_id, cursor_rule_id, actor_issuer, actor_subject, justification, outstanding_disposition_evidence) "
            + "VALUES (:job, 'REPAIR_DECISION', :decision, :occurrence, :rule, :issuer, :subject, :justification, :outstanding) RETURNING id")
        .setParameter("job", jobId).setParameter("decision", decision).setParameter("occurrence", occurrence)
        .setParameter("rule", rule).setParameter("issuer", issuer).setParameter("subject", subject)
        .setParameter("justification", justification).setParameter("outstanding", outstanding).getSingleResult()).longValue();
  }

  public long appendReview(UUID jobId, String decision, String priority, String occurrence, String rule,
      String issuer, String subject, String justification) {
    return appendReview(jobId, decision, priority, occurrence, rule, issuer, subject, justification, false);
  }

  public long appendReview(UUID jobId, String decision, String priority, String occurrence, String rule,
      String issuer, String subject, String justification, boolean outstanding) {
    var event = new JobWorkflowEvent(jobId, decision, priority, occurrence, rule, issuer, subject, justification);
    event.setOutstandingDispositionEvidence(outstanding);
    em.persist(event);
    return event.getId();
  }
}