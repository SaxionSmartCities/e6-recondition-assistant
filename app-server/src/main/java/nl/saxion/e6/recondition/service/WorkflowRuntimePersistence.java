package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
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
import nl.saxion.e6.recondition.repository.WorkflowRuntimeEventDao;
import nl.saxion.e6.recondition.repository.WorkflowRuntimeInvalidationDao;
import nl.saxion.e6.recondition.repository.WorkflowRuntimeOutcomeDao;
import nl.saxion.e6.recondition.repository.WorkflowRuntimeStateDao;

/** Persistence boundary for the independent workflow model; callers must authorize the job. */
@ApplicationScoped
public class WorkflowRuntimePersistence {
  private static final ObjectMapper SNAPSHOT_MAPPER = new ObjectMapper()
      .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
      .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
  @Inject private JobDao jobs;
  @Inject private WorkflowRuntimeStateDao states;
  @Inject private WorkflowRuntimeEventDao events;
  @Inject private WorkflowRuntimeOutcomeDao eventOutcomes;
  @Inject private WorkflowRuntimeInvalidationDao invalidations;

  public record State(String snapshot, WorkflowLifecycle lifecycle, WorkflowCursor cursor, long revision) {}

  public record Event(long id, String type, List<WorkflowOutcome> outcomes, WorkflowInvalidation invalidation) {}

  public Optional<State> readState(UUID jobId, long organizationId) {
    return states.find(jobId, organizationId)
        .map(state -> new State(state.snapshot(), state.lifecycle(), state.cursor(), state.revision()));
  }

  public List<Event> readEvents(UUID jobId, long organizationId) {
    if (jobs.find(jobId, organizationId).isEmpty()) throw new IllegalArgumentException("Job not found");
    return events.findByJob(jobId).stream().map(event -> new Event(event.id(), event.type(),
        eventOutcomes.findByEvent(event.id()), new WorkflowInvalidation(invalidations.findByEvent(event.id())))).toList();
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

    var existing = states.findSnapshot(jobId);
    if (existing.isPresent() && !snapshot.equals(existing.get())) {
      throw new IllegalArgumentException("Workflow snapshot cannot change");
    }
    states.upsert(jobId, snapshot, lifecycle, cursor);
    long event = events.append(jobId, eventType);
    for (var outcome : outcomes) {
      eventOutcomes.append(event, jobId, outcome);
    }
    for (var invalidated : invalidation.rules()) {
      invalidations.append(event, jobId, invalidated);
    }
    job.markWorkflowWrite();
    states.flush();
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