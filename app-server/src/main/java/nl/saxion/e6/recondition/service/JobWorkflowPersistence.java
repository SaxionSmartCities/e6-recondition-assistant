package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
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
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.JobWorkflowEventDao;
import nl.saxion.e6.recondition.repository.JobWorkflowInvalidationDao;
import nl.saxion.e6.recondition.repository.JobWorkflowRuleAnswerDao;
import nl.saxion.e6.recondition.repository.JobWorkflowStateDao;

/** Persistence boundary for the independent workflow model; callers must authorize the job. */
@ApplicationScoped
public class JobWorkflowPersistence {
  private static final ObjectMapper SNAPSHOT_MAPPER = new ObjectMapper()
      .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
      .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
  @Inject private JobDao jobs;
  @Inject private JobRevisionBoundary revisions;
  @Inject private JobWorkflowStateDao states;
  @Inject private JobWorkflowEventDao events;
  @Inject private JobWorkflowRuleAnswerDao eventOutcomes;
  @Inject private JobWorkflowInvalidationDao invalidations;

  public record State(String snapshot, WorkflowLifecycle lifecycle, WorkflowCursor cursor, long revision) {}

  public record Review(WorkflowCursor cursor, WorkflowExecution.Decision decision, WorkflowExecution.Priority priority,
      String issuer, String subject, String justification) {}

  public record Termination(WorkflowCursor cursor, String issuer, String subject, String justification) {}

  public record Event(long id, String type, List<WorkflowOutcome> outcomes, WorkflowInvalidation invalidation, Review review,
      WorkflowCursor cursor, boolean outstandingDispositionEvidence, String resolvedDisposition, Termination termination) {
    public Event(long id, String type, List<WorkflowOutcome> outcomes, WorkflowInvalidation invalidation, Review review,
        WorkflowCursor cursor, boolean outstandingDispositionEvidence, String resolvedDisposition) {
      this(id, type, outcomes, invalidation, review, cursor, outstandingDispositionEvidence, resolvedDisposition, null);
    }
    public Event(long id, String type, List<WorkflowOutcome> outcomes, WorkflowInvalidation invalidation, Review review,
        WorkflowCursor cursor) {
      this(id, type, outcomes, invalidation, review, cursor, false, null);
    }
    public Event(long id, String type, List<WorkflowOutcome> outcomes, WorkflowInvalidation invalidation) {
      this(id, type, outcomes, invalidation, null, null);
    }
    public Event(long id, String type, List<WorkflowOutcome> outcomes, WorkflowInvalidation invalidation, Review review) {
      this(id, type, outcomes, invalidation, review, null);
    }
  }

  static WorkflowExecution.State replay(WorkflowRehydration adapter, List<Event> events, State state) {
    if (events.isEmpty() || !events.getFirst().type().equals("START")
        || !events.getFirst().outcomes().isEmpty() || !events.getFirst().invalidation().rules().isEmpty())
      throw new IllegalStateException("Inconsistent workflow history");
    var ordered = new java.util.ArrayList<WorkflowRehydration.Event>();
    for (var event : events.subList(1, events.size())) {
      if ((event.outstandingDispositionEvidence() && !List.of("ANSWER", "REVIEW").contains(event.type()))
          || (event.resolvedDisposition() != null && !event.type().equals("EVIDENCE_RESOLVED"))
          || (event.termination() != null && !event.type().equals("TERMINATE"))) {
        throw new IllegalStateException("Inconsistent workflow history");
      }
      if (event.type().equals("TERMINATE") && event.termination() != null && event.outcomes().isEmpty()
          && event.invalidation().rules().isEmpty() && event.review() == null && event.cursor() == null
          && event.termination().cursor() != null && event.termination().issuer() != null
          && !event.termination().issuer().isBlank() && event.termination().subject() != null
          && !event.termination().subject().isBlank() && event.termination().justification() != null
          && !event.termination().justification().isBlank()) {
        ordered.add(new WorkflowRehydration.TerminationEvent(event.termination().cursor(), event.termination().justification()));
      } else if (event.type().equals("REVIEW") && event.review() != null && event.outcomes().isEmpty()) {
        var review = event.review();
        ordered.add(new WorkflowRehydration.DecisionEvent(review.cursor(), review.decision(), review.priority(),
            review.issuer() + ":" + review.subject(), review.justification(), event.invalidation(), event.outstandingDispositionEvidence()));
      } else if (event.type().equals("ANSWER") && event.outcomes().size() == 1
          && event.invalidation().rules().isEmpty() && event.review() == null) {
        ordered.add(new WorkflowRehydration.AnswerEvent(event.outcomes().getFirst(), event.outstandingDispositionEvidence()));
      } else if (event.type().equals("EVIDENCE_RESOLVED") && event.outcomes().isEmpty()
          && event.invalidation().rules().isEmpty() && event.review() == null && event.cursor() != null
          && event.resolvedDisposition() != null && !event.outstandingDispositionEvidence()) {
        ordered.add(new WorkflowRehydration.EvidenceResolvedEvent(event.cursor(),
            WorkflowExecution.Status.valueOf(event.resolvedDisposition())));
      } else if (event.type().equals("EVIDENCE_PROGRESS") && event.outcomes().isEmpty()
          && event.invalidation().rules().isEmpty() && event.review() == null && event.cursor() == null
          && event.resolvedDisposition() == null && !event.outstandingDispositionEvidence()) {
        // Evidence progress does not change the execution state.
      } else if (List.of("HELP", "TECH_REVIEW", "HOLD", "RESUME", "GO_BACK", "UNDO").contains(event.type())
          && event.outcomes().isEmpty() && event.review() == null && event.cursor() != null) {
        ordered.add(new WorkflowRehydration.CommandEvent(event.cursor(), WorkflowExecution.Command.valueOf(event.type()),
            event.invalidation()));
      } else {
        throw new IllegalStateException("Inconsistent workflow history");
      }
    }
    try {
      return adapter.rehydrateEvents(ordered, List.of(), state.lifecycle(), state.cursor());
    } catch (IllegalArgumentException | IllegalStateException e) {
      throw new IllegalStateException("Inconsistent workflow replay", e);
    }
  }

  public Optional<State> readState(UUID jobId, long organizationId) {
    return states.find(jobId, organizationId)
        .map(state -> new State(state.snapshot(), state.lifecycle(), state.cursor(), state.revision()));
  }

  public List<Event> readEvents(UUID jobId, long organizationId) {
    if (jobs.find(jobId, organizationId).isEmpty()) throw new IllegalArgumentException("Job not found");
    return events.findByJob(jobId).stream().map(event -> new Event(event.id(), event.type(),
        eventOutcomes.findByEvent(event.id()), new WorkflowInvalidation(invalidations.findByEvent(event.id())),
        event.decision() == null ? null : new Review(new WorkflowCursor(event.occurrence(), event.rule()),
            WorkflowExecution.Decision.valueOf(event.decision()), WorkflowExecution.Priority.valueOf(event.priority()),
            event.issuer(), event.subject(), event.justification()),
       event.decision() != null || event.occurrence() == null || event.type().equals("TERMINATE") ? null : new WorkflowCursor(event.occurrence(), event.rule()),
        event.outstandingDispositionEvidence(), event.resolvedDisposition(),
        event.type().equals("TERMINATE") ? new Termination(new WorkflowCursor(event.occurrence(), event.rule()),
            event.issuer(), event.subject(), event.justification()) : null)).toList();
  }

  /** Caller authorizes the job and verifies that all disposition evidence is resolved. */
  @Transactional(rollbackOn = Exception.class)
  public long resolveEvidence(UUID jobId, long organizationId, long expectedVersion, State expectedState,
      String disposition) {
    var job = revisions.lock(jobId, organizationId).orElseThrow(() -> new IllegalArgumentException("Job not found"));
    revisions.requireRevision(job, expectedVersion);
    var current = readState(jobId, organizationId).orElseThrow(() -> new IllegalStateException("Workflow not initialized"));
    if (!current.equals(expectedState) || current.lifecycle() != WorkflowLifecycle.PENDING_EVIDENCE)
      throw new IllegalStateException("Not the pending workflow state");
    WorkflowSnapshot snapshot;
    try {
      snapshot = SNAPSHOT_MAPPER.readValue(current.snapshot(), WorkflowSnapshot.class);
    } catch (com.fasterxml.jackson.core.JacksonException e) {
      throw new IllegalStateException("Invalid workflow snapshot", e);
    }
    var previous = replay(new WorkflowRehydration(snapshot), readEvents(jobId, organizationId), current);
    var target = WorkflowExecution.Status.valueOf(disposition);
    var next = WorkflowExecution.resolveEvidence(previous, previous.cursor(), target);
    long event = events.appendResolution(jobId, current.cursor().occurrenceId(), current.cursor().ruleId(), target.name());
    states.upsert(jobId, current.snapshot(), WorkflowLifecycle.valueOf(next.status().name()), current.cursor());
    job.markWorkflowWrite();
    states.flush();
    return event;
  }

  /** Records a non-final evidence operation without changing the execution state. */
  @Transactional(rollbackOn = Exception.class)
  public long recordEvidenceProgress(UUID jobId, long organizationId, long expectedVersion) {
    var job = revisions.lock(jobId, organizationId).orElseThrow(() -> new IllegalArgumentException("Job not found"));
    revisions.requireRevision(job, expectedVersion);
    var current = readState(jobId, organizationId).orElseThrow(() -> new IllegalStateException("Workflow not initialized"));
    if (List.of(WorkflowLifecycle.COMPLETED, WorkflowLifecycle.SCRAPPED, WorkflowLifecycle.TERMINATED,
        WorkflowLifecycle.FAILED).contains(current.lifecycle())) throw new IllegalStateException("Workflow is closed");
    long event = events.append(jobId, "EVIDENCE_PROGRESS");
    job.markWorkflowWrite();
    states.flush();
    return event;
  }

  @Transactional(rollbackOn = Exception.class)
  public long write(UUID jobId, long organizationId, long expectedVersion, String snapshot,
      WorkflowLifecycle lifecycle, WorkflowCursor cursor, String eventType,
      List<WorkflowOutcome> outcomes, WorkflowInvalidation invalidation) {
    return write(jobId, organizationId, expectedVersion, snapshot, lifecycle, cursor, eventType, outcomes, invalidation, null);
  }

  @Transactional(rollbackOn = Exception.class)
  public long write(UUID jobId, long organizationId, long expectedVersion, String snapshot,
      WorkflowLifecycle lifecycle, WorkflowCursor cursor, String eventType,
      List<WorkflowOutcome> outcomes, WorkflowInvalidation invalidation, Review review) {
    return writeInternal(jobId, organizationId, expectedVersion, snapshot, lifecycle, cursor, eventType,
        outcomes, invalidation, review, null);
  }

  @Transactional(rollbackOn = Exception.class)
  public long writeTermination(UUID jobId, long organizationId, long expectedVersion, String snapshot,
      WorkflowLifecycle lifecycle, WorkflowCursor cursor, Termination termination) {
    Objects.requireNonNull(termination, "termination");
    if (lifecycle != WorkflowLifecycle.TERMINATED || cursor == null || !Objects.equals(cursor, termination.cursor())
        || termination.issuer() == null || termination.issuer().isBlank()
        || termination.subject() == null || termination.subject().isBlank()
        || termination.justification() == null || termination.justification().isBlank()) {
      throw new IllegalArgumentException("Invalid termination");
    }
    return writeInternal(jobId, organizationId, expectedVersion, snapshot, lifecycle, cursor, "TERMINATE",
        List.of(), new WorkflowInvalidation(List.of()), null, termination);
  }

  private long writeInternal(UUID jobId, long organizationId, long expectedVersion, String snapshot,
      WorkflowLifecycle lifecycle, WorkflowCursor cursor, String eventType,
      List<WorkflowOutcome> outcomes, WorkflowInvalidation invalidation, Review review, Termination termination) {
    validateSnapshot(snapshot);
    Objects.requireNonNull(lifecycle, "lifecycle");
    if (eventType == null || eventType.isBlank()) throw new IllegalArgumentException("eventType required");
    if (eventType.equals("TERMINATE") && termination == null) throw new IllegalArgumentException("Termination details required");
    outcomes = List.copyOf(outcomes);
    Objects.requireNonNull(invalidation, "invalidation");
    var job = revisions.lock(jobId, organizationId).orElseThrow(() -> new IllegalArgumentException("Job not found"));
    revisions.requireRevision(job, expectedVersion);

    var existing = states.findSnapshot(jobId);
    if (existing.isPresent() && !snapshot.equals(existing.get())) {
      throw new IllegalArgumentException("Workflow snapshot cannot change");
    }
    boolean command = List.of("HELP", "TECH_REVIEW", "HOLD", "RESUME", "GO_BACK", "UNDO").contains(eventType);
    boolean pendingDisposition = lifecycle == WorkflowLifecycle.PENDING_EVIDENCE;
    if (pendingDisposition && !(eventType.equals("ANSWER") && review == null
        || eventType.equals("REVIEW") && review != null)) {
      throw new IllegalArgumentException("Pending evidence requires an answer or review decision");
    }
    WorkflowCursor eventCursor = command ? states.find(jobId, organizationId)
        .orElseThrow(() -> new IllegalStateException("Workflow not initialized")).cursor() : null;
    states.upsert(jobId, snapshot, lifecycle, cursor);
    long event = termination != null ? events.appendTermination(jobId, termination.cursor().occurrenceId(),
            termination.cursor().ruleId(), termination.issuer(), termination.subject(), termination.justification())
        : review != null ? events.appendReview(jobId, review.decision().name(), review.priority().name(), review.cursor().occurrenceId(),
            review.cursor().ruleId(), review.issuer(), review.subject(), review.justification(), pendingDisposition)
        : command ? events.appendCommand(jobId, eventType, eventCursor.occurrenceId(), eventCursor.ruleId())
        : pendingDisposition ? events.appendPendingAnswer(jobId)
        : events.append(jobId, eventType);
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
          || (root.path("formatVersion").intValue() != WorkflowSnapshot.FORMAT_VERSION
              && root.path("formatVersion").intValue() != WorkflowSnapshot.FAMILY_TYPE_FORMAT_VERSION)) {
        throw new IllegalArgumentException("Unsupported workflow snapshot format");
      }
      SNAPSHOT_MAPPER.treeToValue(root, WorkflowSnapshot.class);
    } catch (com.fasterxml.jackson.core.JacksonException | RuntimeException e) {
      throw new IllegalArgumentException("Invalid workflow snapshot", e);
    }
  }
}