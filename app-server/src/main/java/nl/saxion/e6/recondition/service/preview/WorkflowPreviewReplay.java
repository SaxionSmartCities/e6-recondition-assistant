package nl.saxion.e6.recondition.service.preview;

import java.util.List;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;

/** Stateless, evidence-free replay of a pinned workflow snapshot. */
public final class WorkflowPreviewReplay {
  public static final int MAX_EVENTS = 1000;

  /** FREE must be established by the caller from the configuration, not from the snapshot alone. */
  public enum EvidenceEligibility { FREE, REQUIRED, UNKNOWN }

  public sealed interface Event permits Answer, Command, Review, Evidence, Lifecycle {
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

  public record Evidence(WorkflowCursor cursor) implements Event {}

  public record Lifecycle(WorkflowCursor cursor, String transition) implements Event {}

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
      List<WorkflowExecution.Score> scores) {}

  public Result replay(WorkflowSnapshot snapshot, History history) {
    Objects.requireNonNull(history);
    if (history.evidenceEligibility() != EvidenceEligibility.FREE) {
      throw new IllegalArgumentException("Required or unknown evidence is unsupported");
    }
    var adapter = new WorkflowRehydration(Objects.requireNonNull(snapshot));
    var state = adapter.start();
    for (Event event : history.events()) {
      if (event instanceof Evidence || event instanceof Lifecycle) {
        throw new IllegalArgumentException("Evidence and lifecycle events are unsupported");
      }
      if (!adapter.identity(state.cursor()).equals(event.cursor())) {
        throw new IllegalArgumentException("Stale or unknown cursor");
      }
      if (event instanceof Answer answer) {
        state = WorkflowExecution.answer(state, state.cursor(), answer.outcome(), false);
      } else if (event instanceof Command command) {
        state = WorkflowExecution.command(state, state.cursor(), command.command());
      } else if (event instanceof Review review) {
        if (review.decision() == WorkflowExecution.Decision.REPAIR) {
          throw new IllegalArgumentException("Repair lifecycle is unsupported");
        }
        state = WorkflowExecution.review(state, state.cursor(), review.decision(), review.justification());
      }
    }
    return new Result(adapter.identity(state.cursor()), state.status(), state.priority(),
        state.intendedDisposition(), state.outcomes(), state.scores());
  }
}