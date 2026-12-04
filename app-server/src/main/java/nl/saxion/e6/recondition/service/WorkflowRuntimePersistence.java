package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.repository.JobDao;

/** Persistence boundary for the independent workflow model; callers must authorize the job. */
@ApplicationScoped
public class WorkflowRuntimePersistence {
  private static final ObjectMapper SNAPSHOT_MAPPER = new ObjectMapper()
      .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
      .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
  @Inject private EntityManager em;
  @Inject private JobDao jobs;

  public record State(String snapshot, WorkflowLifecycle lifecycle, WorkflowCursor cursor, long revision) {}

  public record Event(long id, String type, List<WorkflowOutcome> outcomes, WorkflowInvalidation invalidation) {}

  public Optional<State> readState(UUID jobId, long organizationId) {
    var rows = em.createNativeQuery("select s.snapshot, s.lifecycle, s.cursor_occurrence_id, s.cursor_rule_id, j.record_version "
            + "from workflow_runtime_state s join job j on j.id = s.job_id where j.id = :job and j.organization_id = :org")
        .setParameter("job", jobId).setParameter("org", organizationId).getResultList();
    if (rows.isEmpty()) return Optional.empty();
    var row = (Object[]) rows.getFirst();
    var cursor = row[2] == null ? null : new WorkflowCursor((String) row[2], (String) row[3]);
    return Optional.of(new State((String) row[0], WorkflowLifecycle.valueOf((String) row[1]), cursor, ((Number) row[4]).longValue()));
  }

  public List<Event> readEvents(UUID jobId, long organizationId) {
    if (jobs.find(jobId, organizationId).isEmpty()) throw new IllegalArgumentException("Job not found");
    var rows = em.createNativeQuery("select id, event_type from workflow_runtime_event where job_id = :job order by id")
        .setParameter("job", jobId).getResultList();
    return rows.stream().map(value -> {
      var row = (Object[]) value;
      long id = ((Number) row[0]).longValue();
      var answers = em.createNativeQuery("select occurrence_id, rule_id, answer from workflow_runtime_outcome where event_id = :event order by occurrence_id, rule_id")
          .setParameter("event", id).getResultList();
      List<WorkflowOutcome> outcomes = answers.stream().map(value2 -> {
        var answer = (Object[]) value2;
        return new WorkflowOutcome(new WorkflowCursor((String) answer[0], (String) answer[1]),
            WorkflowOutcome.Answer.valueOf((String) answer[2]));
      }).toList();
      var invalidated = em.createNativeQuery("select occurrence_id, rule_id from workflow_runtime_invalidation where event_id = :event order by occurrence_id, rule_id")
          .setParameter("event", id).getResultList();
      List<WorkflowCursor> cursors = invalidated.stream().map(value2 -> {
        var rule = (Object[]) value2;
        return new WorkflowCursor((String) rule[0], (String) rule[1]);
      }).toList();
      return new Event(id, (String) row[1], outcomes, new WorkflowInvalidation(cursors));
    }).toList();
  }

  @Transactional(rollbackOn = Exception.class)
  public long write(UUID jobId, long organizationId, long expectedVersion, String snapshot,
      WorkflowLifecycle lifecycle, WorkflowCursor cursor, String eventType,
      List<WorkflowOutcome> outcomes, WorkflowInvalidation invalidation) {
    validateSnapshot(snapshot);
    Objects.requireNonNull(lifecycle, "lifecycle");
    if (eventType == null || eventType.isBlank()) throw new IllegalArgumentException("eventType required");
    outcomes = List.copyOf(outcomes);
    Objects.requireNonNull(invalidation, "invalidation");
    var job = jobs.lock(jobId, organizationId).orElseThrow(() -> new IllegalArgumentException("Job not found"));
    if (job.getVersion() != expectedVersion) throw new OptimisticLockException("Stale job revision");

    var existing = em.createNativeQuery("select snapshot from workflow_runtime_state where job_id = :job")
        .setParameter("job", jobId).getResultList();
    if (!existing.isEmpty() && !snapshot.equals(existing.getFirst())) {
      throw new IllegalArgumentException("Workflow snapshot cannot change");
    }
    em.createNativeQuery("insert into workflow_runtime_state (job_id, snapshot, lifecycle, cursor_occurrence_id, cursor_rule_id) "
            + "values (:job, :snapshot, :lifecycle, :occurrence, :rule) on conflict (job_id) do update "
            + "set lifecycle = excluded.lifecycle, cursor_occurrence_id = excluded.cursor_occurrence_id, cursor_rule_id = excluded.cursor_rule_id")
        .setParameter("job", jobId).setParameter("snapshot", snapshot).setParameter("lifecycle", lifecycle.name())
        .setParameter("occurrence", cursor == null ? null : cursor.occurrenceId())
        .setParameter("rule", cursor == null ? null : cursor.ruleId()).executeUpdate();
    Number event = (Number) em.createNativeQuery("insert into workflow_runtime_event (job_id, event_type) values (:job, :type) returning id")
        .setParameter("job", jobId).setParameter("type", eventType).getSingleResult();
    for (var outcome : outcomes) {
      em.createNativeQuery("insert into workflow_runtime_outcome (event_id, job_id, occurrence_id, rule_id, answer) values (:event, :job, :occurrence, :rule, :answer)")
          .setParameter("event", event.longValue()).setParameter("job", jobId)
          .setParameter("occurrence", outcome.cursor().occurrenceId()).setParameter("rule", outcome.cursor().ruleId())
          .setParameter("answer", outcome.answer().name()).executeUpdate();
    }
    for (var invalidated : invalidation.rules()) {
      em.createNativeQuery("insert into workflow_runtime_invalidation (event_id, job_id, occurrence_id, rule_id) values (:event, :job, :occurrence, :rule)")
          .setParameter("event", event.longValue()).setParameter("job", jobId)
          .setParameter("occurrence", invalidated.occurrenceId()).setParameter("rule", invalidated.ruleId()).executeUpdate();
    }
    job.markWorkflowWrite();
    em.flush();
    return job.getVersion();
  }

  static void validateSnapshot(String snapshot) {
    if (snapshot == null) throw new IllegalArgumentException("Workflow snapshot required");
    try {
      var root = SNAPSHOT_MAPPER.readTree(snapshot);
      if (root == null || !root.isObject() || !root.path("formatVersion").isIntegralNumber()
          || !root.path("formatVersion").canConvertToInt()
          || root.path("formatVersion").intValue() != WorkflowSnapshot.FORMAT_VERSION) {
        throw new IllegalArgumentException("Unsupported workflow snapshot format");
      }
      SNAPSHOT_MAPPER.treeToValue(root, WorkflowSnapshot.class);
    } catch (com.fasterxml.jackson.core.JacksonException | RuntimeException e) {
      throw new IllegalArgumentException("Invalid workflow snapshot", e);
    }
  }
}