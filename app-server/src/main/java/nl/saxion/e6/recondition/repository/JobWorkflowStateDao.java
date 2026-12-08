package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowState;
import nl.saxion.e6.recondition.domain.projection.WorkflowRuntimeStateSummary;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;

@ApplicationScoped
public class JobWorkflowStateDao {
  @Inject private EntityManager em;
  @Inject private JobDao jobs;

  public Optional<WorkflowRuntimeStateSummary> find(long jobId, long organizationId) {
    var rows = em.createQuery("select s, j.version from JobWorkflowState s, Job j "
            + "where j.id = s.jobId and j.id = :job and j.organization.id = :org", Object[].class)
        .setParameter("job", jobId).setParameter("org", organizationId).getResultList();
    if (rows.isEmpty()) return Optional.empty();
    var row = rows.getFirst();
    var state = (JobWorkflowState) row[0];
    return Optional.of(new WorkflowRuntimeStateSummary(state.getSnapshot(), state.getLifecycle(), state.getCursor(), (Long) row[1]));
  }

  public Optional<String> findSnapshot(long jobId) {
    return Optional.ofNullable(em.find(JobWorkflowState.class, jobId)).map(JobWorkflowState::getSnapshot);
  }

  public void upsert(long jobId, String snapshot, WorkflowLifecycle lifecycle, WorkflowCursor cursor) {
    jobs.lock(jobId);
    var state = em.find(JobWorkflowState.class, jobId);
    if (state == null) {
      em.persist(new JobWorkflowState(jobId, snapshot, lifecycle, cursor));
    } else {
      state.update(lifecycle, cursor);
    }
  }

  public void flush() { em.flush(); }
}