package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;

@ApplicationScoped
public class WorkflowRuntimeStateDao {
  @Inject private EntityManager em;

  public record State(String snapshot, WorkflowLifecycle lifecycle, WorkflowCursor cursor, long revision) {}

  public Optional<State> find(UUID jobId, long organizationId) {
    var rows = em.createNativeQuery("select s.snapshot, s.lifecycle, s.cursor_occurrence_id, s.cursor_rule_id, j.record_version "
            + "from workflow_runtime_state s join job j on j.id = s.job_id where j.id = :job and j.organization_id = :org")
        .setParameter("job", jobId).setParameter("org", organizationId).getResultList();
    if (rows.isEmpty()) return Optional.empty();
    var row = (Object[]) rows.getFirst();
    var cursor = row[2] == null ? null : new WorkflowCursor((String) row[2], (String) row[3]);
    return Optional.of(new State((String) row[0], WorkflowLifecycle.valueOf((String) row[1]), cursor, ((Number) row[4]).longValue()));
  }

  public Optional<String> findSnapshot(UUID jobId) {
    var rows = em.createNativeQuery("select snapshot from workflow_runtime_state where job_id = :job")
        .setParameter("job", jobId).getResultList();
    return rows.isEmpty() ? Optional.empty() : Optional.of((String) rows.getFirst());
  }

  public void upsert(UUID jobId, String snapshot, WorkflowLifecycle lifecycle, WorkflowCursor cursor) {
    em.createNativeQuery("insert into workflow_runtime_state (job_id, snapshot, lifecycle, cursor_occurrence_id, cursor_rule_id) "
            + "values (:job, :snapshot, :lifecycle, :occurrence, :rule) on conflict (job_id) do update "
            + "set lifecycle = excluded.lifecycle, cursor_occurrence_id = excluded.cursor_occurrence_id, cursor_rule_id = excluded.cursor_rule_id")
        .setParameter("job", jobId).setParameter("snapshot", snapshot).setParameter("lifecycle", lifecycle.name())
        .setParameter("occurrence", cursor == null ? null : cursor.occurrenceId())
        .setParameter("rule", cursor == null ? null : cursor.ruleId()).executeUpdate();
  }

  public void flush() { em.flush(); }
}