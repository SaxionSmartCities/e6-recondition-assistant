package nl.saxion.e6.recondition.service.preview;

import java.util.List;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;

/** Stateless replay of a pinned workflow snapshot. */
public final class WorkflowPreviewReplay {
  public static final int MAX_EVENTS = 1000;

  /** Historical enum preserved for compatibility. */
  public enum EvidenceEligibility { FREE, REQUIRED, UNKNOWN }

  public sealed interface Event permits Answer, Command, Review, Repair, ResolveEvidence {
    WorkflowCursor cursor();
  }

  public record Answer(WorkflowCursor cursor, WorkflowExecution.Outcome outcome) implements Event {
    public Answer {
      Objects.requireNonNull(cursor);
      Objects.requireNonNull(outcome);
    }
  }

  public record Command(WorkflowCursor cursor, WorkflowExecution.Command command) implements Event {
    public Command {
      Objects.requireNonNull(cursor);
      Objects.requireNonNull(command);
    }
  }

  public record Review(WorkflowCursor cursor, WorkflowExecution.Decision decision, String justification)
      implements Event {
    public Review {
      Objects.requireNonNull(cursor);
      Objects.requireNonNull(decision);
    }
  }

  public record Repair(WorkflowCursor cursor, WorkflowExecution.RepairDecision decision, String justification)
      implements Event {
    public Repair {
      Objects.requireNonNull(cursor);
      Objects.requireNonNull(decision);
    }
  }

  public record ResolveEvidence(WorkflowCursor cursor, boolean waived) implements Event {
    public ResolveEvidence {
      Objects.requireNonNull(cursor);
    }
  }

  public record History(EvidenceEligibility evidenceEligibility, List<Event> events) {
    public History {
      Objects.requireNonNull(evidenceEligibility);
      Objects.requireNonNull(events);
      if (events.size() > MAX_EVENTS) {
        throw new IllegalArgumentException("Too many preview events");
      }
      events = List.copyOf(events);
    }
  }

  public record Result(
      WorkflowCursor cursor,
      WorkflowExecution.Status status,
      WorkflowExecution.Priority priority,
      WorkflowExecution.Status intendedDisposition,
      List<List<WorkflowExecution.Outcome>> outcomes,
      List<WorkflowExecution.Score> scores,
      String handlingInstructions) {
    public Result(
        WorkflowCursor cursor,
        WorkflowExecution.Status status,
        WorkflowExecution.Priority priority,
        WorkflowExecution.Status intendedDisposition,
        List<List<WorkflowExecution.Outcome>> outcomes,
        List<WorkflowExecution.Score> scores) {
      this(cursor, status, priority, intendedDisposition, outcomes, scores, null);
    }
  }

  public Result replay(WorkflowSnapshot snapshot, History history) {
    Objects.requireNonNull(history);
    var adapter = new WorkflowRehydration(Objects.requireNonNull(snapshot));
    var state = adapter.start();
    for (Event event : history.events()) {
      if (state.cursor() == null || !adapter.identity(state.cursor()).equals(event.cursor())) {
        throw new IllegalArgumentException("Stale or unknown cursor");
      }
      if (event instanceof Answer answer) {
        var temp = WorkflowExecution.answer(state, state.cursor(), answer.outcome(), false);
        if (temp.status() == WorkflowExecution.Status.COMPLETED
            || temp.status() == WorkflowExecution.Status.SCRAPPED) {
          if (hasOutstandingDispositionEvidence(snapshot, temp)) {
            state = WorkflowExecution.answer(state, state.cursor(), answer.outcome(), true);
          } else {
            state = temp;
          }
        } else {
          state = temp;
        }
      } else if (event instanceof Command command) {
        state = WorkflowExecution.command(state, state.cursor(), command.command());
      } else if (event instanceof Review review) {
        if (review.decision() == WorkflowExecution.Decision.SCRAP_DEVICE) {
          boolean pending = hasOutstandingDispositionEvidence(snapshot, state);
          state = WorkflowExecution.review(state, state.cursor(), review.decision(), review.justification(), pending);
        } else {
          state = WorkflowExecution.review(state, state.cursor(), review.decision(), review.justification(), false);
        }
      } else if (event instanceof Repair repair) {
        if (state.status() != WorkflowExecution.Status.IN_REPAIR) {
          throw new IllegalStateException("Job is not in repair");
        }
        if (repair.decision() == WorkflowExecution.RepairDecision.SCRAP_DEVICE) {
          boolean pending = hasOutstandingDispositionEvidence(snapshot, state);
          state = WorkflowExecution.repairDecision(state, state.cursor(), repair.decision(), repair.justification(), pending);
        } else {
          state = WorkflowExecution.repairDecision(state, state.cursor(), repair.decision(), repair.justification(), false);
        }
      } else if (event instanceof ResolveEvidence) {
        if (state.status() != WorkflowExecution.Status.PENDING_EVIDENCE) {
          throw new IllegalStateException("Job is not pending evidence");
        }
        state = WorkflowExecution.resolveEvidence(state, state.cursor(), state.intendedDisposition());
      }
    }

    String handlingInstructions = null;
    if (state.cursor() != null) {
      var currentRule = snapshot.sections().get(state.cursor().section()).rules().get(state.cursor().rule());
      if (currentRule.handlingInstructions() != null && !currentRule.handlingInstructions().isBlank()) {
        handlingInstructions = currentRule.handlingInstructions();
      }
    }
    for (int s = 0; s < state.outcomes().size(); s++) {
      List<WorkflowExecution.Outcome> sectionOutcomes = state.outcomes().get(s);
      for (int r = 0; r < sectionOutcomes.size(); r++) {
        if (sectionOutcomes.get(r) == WorkflowExecution.Outcome.FAIL) {
          var rule = snapshot.sections().get(s).rules().get(r);
          if (rule.type() == nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE
              && rule.handlingInstructions() != null && !rule.handlingInstructions().isBlank()) {
            handlingInstructions = rule.handlingInstructions();
          }
        }
      }
    }

    return new Result(
        state.cursor() == null ? null : adapter.identity(state.cursor()),
        state.status(),
        state.priority(),
        state.intendedDisposition(),
        state.outcomes(),
        state.scores(),
        handlingInstructions);
  }

  private static boolean hasDefectEvidence(WorkflowSnapshot snapshot, WorkflowExecution.State state) {
    for (int s = 0; s < state.outcomes().size(); s++) {
      var outcomes = state.outcomes().get(s);
      for (int r = 0; r < outcomes.size(); r++) {
        if (outcomes.get(r) == WorkflowExecution.Outcome.FAIL) {
          var rule = snapshot.sections().get(s).rules().get(r);
          if (rule.photoRequired()) {
            return true;
          }
        }
      }
    }
    return false;
  }

  private static boolean hasOutstandingDispositionEvidence(WorkflowSnapshot snapshot, WorkflowExecution.State state) {
    return snapshot.finalPhotoRequired() || hasDefectEvidence(snapshot, state);
  }
}