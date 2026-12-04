package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.OptimisticLockException;
import java.util.Optional;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.repository.JobDao;

/** Job-wide locking and revision checks; callers own transactions and authorization. */
@ApplicationScoped
public class JobRevisionBoundary {
  @Inject JobDao jobs;

  public Optional<Job> lock(UUID jobId, long organizationId) {
    return jobs.lock(jobId, organizationId);
  }

  public void requireRevision(Job job, long expectedRevision) {
    if (job.getVersion() != expectedRevision) throw new OptimisticLockException("Stale job revision");
  }
}