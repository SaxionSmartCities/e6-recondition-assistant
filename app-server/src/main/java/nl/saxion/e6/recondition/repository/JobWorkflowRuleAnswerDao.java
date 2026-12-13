package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowRuleAnswer;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;

@ApplicationScoped
public class JobWorkflowRuleAnswerDao {
  @Inject private EntityManager em;

  public List<WorkflowOutcome> findByEvent(long eventId) {
    return em.createQuery("select o from JobWorkflowRuleAnswer o where o.id.eventId = :event "
            + "order by o.id.occurrenceId, o.id.ruleId", JobWorkflowRuleAnswer.class)
        .setParameter("event", eventId).getResultList().stream().map(JobWorkflowRuleAnswer::toOutcome).toList();
  }

  public void append(long eventId, long jobId, WorkflowOutcome outcome) {
    append(eventId, em.getReference(Job.class, jobId), outcome);
  }

  public void append(long eventId, Job job, WorkflowOutcome outcome) {
    em.persist(new JobWorkflowRuleAnswer(eventId, job, outcome));
  }
}