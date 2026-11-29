package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.JobAttempt;
import nl.saxion.e6.recondition.domain.entity.JobEscalationHistory;
import nl.saxion.e6.recondition.domain.entity.JobIdempotencyResult;
import nl.saxion.e6.recondition.domain.entity.JobStep;

@ApplicationScoped
public class JobHistoryDao {
  @Inject private EntityManager em;

  public void saveStep(JobStep step) { em.persist(step); }
  public void appendAttempt(JobAttempt attempt) { em.persist(attempt); }
  public void appendEscalation(JobEscalationHistory event) { em.persist(event); }
  public void saveResult(JobIdempotencyResult result) { em.persist(result); }

  public List<JobStep> steps(UUID jobId) {
    return em.createQuery("select s from JobStep s where s.jobId = :job order by s.position", JobStep.class)
        .setParameter("job", jobId).getResultList();
  }
  public List<JobAttempt> attempts(long stepId) {
    return em.createQuery("select a from JobAttempt a where a.jobStepId = :step order by a.id", JobAttempt.class)
        .setParameter("step", stepId).getResultList();
  }
  public List<JobEscalationHistory> escalations(UUID jobId) {
    return em.createQuery("select e from JobEscalationHistory e where e.jobId = :job order by e.id", JobEscalationHistory.class)
        .setParameter("job", jobId).getResultList();
  }
  public Optional<JobIdempotencyResult> result(UUID jobId, String key) {
    return em.createQuery("select r from JobIdempotencyResult r where r.jobId = :job and r.idempotencyKey = :key", JobIdempotencyResult.class)
        .setParameter("job", jobId).setParameter("key", key).getResultStream().findFirst();
  }
}