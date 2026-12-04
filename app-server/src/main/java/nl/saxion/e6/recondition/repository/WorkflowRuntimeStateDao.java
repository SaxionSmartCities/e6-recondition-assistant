package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.WorkflowRuntimeState;
import nl.saxion.e6.recondition.domain.projection.WorkflowRuntimeStateSummary;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;

@ApplicationScoped
public class WorkflowRuntimeStateDao {
  @Inject private EntityManager em;

  public Optional<WorkflowRuntimeStateSummary> find(UUID jobId, long organizationId) {
    var rows = em.createQuery("select s, j.version from WorkflowRuntimeState s, Job j "
            + "where j.id = s.jobId and j.id = :job and j.organizationId = :org", Object[].class)
        .setParameter("job", jobId).setParameter("org", organizationId).getResultList();
    if (rows.isEmpty()) return Optional.empty();
    var row = rows.getFirst();
    var state = (WorkflowRuntimeState) row[0];
    return Optional.of(new WorkflowRuntimeStateSummary(state.getSnapshot(), state.getLifecycle(), state.getCursor(), (Long) row[1]));
  }

  public Optional<String> findSnapshot(UUID jobId) {
    return Optional.ofNullable(em.find(WorkflowRuntimeState.class, jobId)).map(WorkflowRuntimeState::getSnapshot);
  }

  public void upsert(UUID jobId, String snapshot, WorkflowLifecycle lifecycle, WorkflowCursor cursor) {
    em.find(Job.class, jobId, LockModeType.PESSIMISTIC_WRITE);
    var state = em.find(WorkflowRuntimeState.class, jobId);
    if (state == null) {
      em.persist(new WorkflowRuntimeState(jobId, snapshot, lifecycle, cursor));
    } else {
      state.update(lifecycle, cursor);
    }
  }

  public void flush() { em.flush(); }
}