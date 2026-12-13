package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowEvent;
import nl.saxion.e6.recondition.domain.projection.WorkflowRuntimeEventSummary;

@ApplicationScoped
public class JobWorkflowEventDao {
  @Inject private EntityManager em;

  public List<WorkflowRuntimeEventSummary> findByJob(long jobId) {
    return em.createQuery("select new nl.saxion.e6.recondition.domain.projection.WorkflowRuntimeEventSummary(e.id, e.eventType, "
            + "e.decision, e.priority, e.cursor.occurrenceId, e.cursor.ruleId, e.actorIssuer, e.actorSubject, e.justification, "
            + "e.outstandingDispositionEvidence, e.resolvedDisposition) "
            + "from JobWorkflowEvent e where e.job.id = :job order by e.id", WorkflowRuntimeEventSummary.class)
        .setParameter("job", jobId).getResultList();
  }

  /** Time of the latest event that can change the workflow state; evidence progress is excluded. */
  public Optional<OffsetDateTime> lastTransitionAt(long jobId) {
    return Optional.ofNullable(em.createQuery("select max(e.recordedAt) from JobWorkflowEvent e "
            + "where e.job.id = :job and e.eventType <> 'EVIDENCE_PROGRESS'", OffsetDateTime.class)
        .setParameter("job", jobId).getSingleResult());
  }

  public long append(long jobId, String type) {
    var event = new JobWorkflowEvent(em.getReference(Job.class, jobId), type);
    em.persist(event);
    return event.getId();
  }

  public long appendPendingAnswer(long jobId) {
    var event = new JobWorkflowEvent(em.getReference(Job.class, jobId), "ANSWER");
    event.setOutstandingDispositionEvidence(true);
    em.persist(event);
    return event.getId();
  }

  public long appendResolution(long jobId, String occurrence, String rule, String disposition) {
    var event = new JobWorkflowEvent(em.getReference(Job.class, jobId), "EVIDENCE_RESOLVED", occurrence, rule);
    event.setResolvedDisposition(disposition);
    em.persist(event);
    return event.getId();
  }

  public long appendCommand(long jobId, String type, String occurrence, String rule) {
    var event = new JobWorkflowEvent(em.getReference(Job.class, jobId), type, occurrence, rule);
    em.persist(event);
    return event.getId();
  }

  public long appendTermination(long jobId, String occurrence, String rule, String issuer, String subject,
      String justification) {
    return ((Number) em.createNativeQuery("INSERT INTO job_workflow_event "
            + "(job_id, event_type, cursor_occurrence_id, cursor_rule_id, actor_issuer, actor_subject, justification) "
            + "VALUES (:job, 'TERMINATE', :occurrence, :rule, :issuer, :subject, :justification) RETURNING id")
        .setParameter("job", jobId).setParameter("occurrence", occurrence).setParameter("rule", rule)
        .setParameter("issuer", issuer).setParameter("subject", subject).setParameter("justification", justification)
        .getSingleResult()).longValue();
  }

  public long appendRepairDecision(long jobId, String decision, String occurrence, String rule,
      String issuer, String subject, String justification, boolean outstanding) {
    return ((Number) em.createNativeQuery("INSERT INTO job_workflow_event "
            + "(job_id, event_type, decision, cursor_occurrence_id, cursor_rule_id, actor_issuer, actor_subject, justification, outstanding_disposition_evidence) "
            + "VALUES (:job, 'REPAIR_DECISION', :decision, :occurrence, :rule, :issuer, :subject, :justification, :outstanding) RETURNING id")
        .setParameter("job", jobId).setParameter("decision", decision).setParameter("occurrence", occurrence)
        .setParameter("rule", rule).setParameter("issuer", issuer).setParameter("subject", subject)
        .setParameter("justification", justification).setParameter("outstanding", outstanding).getSingleResult()).longValue();
  }

  public long appendReview(long jobId, String decision, String priority, String occurrence, String rule,
      String issuer, String subject, String justification) {
    return appendReview(jobId, decision, priority, occurrence, rule, issuer, subject, justification, false);
  }

  public long appendReview(long jobId, String decision, String priority, String occurrence, String rule,
      String issuer, String subject, String justification, boolean outstanding) {
    var event = new JobWorkflowEvent(em.getReference(Job.class, jobId), decision, priority, occurrence, rule, issuer, subject, justification);
    event.setOutstandingDispositionEvidence(outstanding);
    em.persist(event);
    return event.getId();
  }
}