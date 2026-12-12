package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.projection.WorkflowDashboardRow;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.JobWorkflowEventDao;

@ApplicationScoped
public class WorkflowDashboardService {
  @Inject JobAuthorization authorization;
  @Inject JobDao jobs;
  @Inject JobWorkflowPersistence runtime;
  @Inject JobWorkflowEventDao events;
  @Inject ObjectMapper json;

  private record Scope(Long organizationId, Long operatorId) {}
  public record Stats(long active, long escalated, long completed) {}

  /** Active escalation details derived from the replayed workflow history. */
  public record Escalation(OffsetDateTime escalatedAt, WorkflowExecution.EscalationCause cause,
      String ruleId, String ruleDisplayName) {}

  /** A queue row enriched with the job's pinned workflow position and escalation. */
  public record QueueEntry(WorkflowDashboardRow row, OffsetDateTime lastActivityAt,
      String sectionKey, String sectionName, Escalation escalation) {}

  private Scope scope() {
    var actor = authorization.access(false);
    if (authorization.hasVerifiedRole(actor, "administrator")) return new Scope(null, null);
    boolean elevated = authorization.hasVerifiedRole(actor, "supervisor")
        || authorization.hasVerifiedRole(actor, "technician");
    return new Scope(actor.getOrganization().getId(), elevated ? null : actor.getId());
  }

  @Transactional
  public List<QueueEntry> queue(String view, int offset, int limit) {
    if (view == null || !List.of("active", "escalated", "completed").contains(view) || offset < 0 || limit < 1 || limit > 100)
      throw new IllegalArgumentException("Invalid view or pagination");
    var scope = scope();
    var snapshots = new HashMap<Long, WorkflowSnapshot>();
    return jobs.dashboardQueue(scope.organizationId(), scope.operatorId(), view, offset, limit).stream()
        .map(row -> entry(row, snapshots)).toList();
  }

  @Transactional
  public Stats stats() {
    var scope = scope();
    return new Stats(jobs.dashboardCount(scope.organizationId(), scope.operatorId(), "active"),
        jobs.dashboardCount(scope.organizationId(), scope.operatorId(), "escalated"),
        jobs.dashboardCount(scope.organizationId(), scope.operatorId(), "completed"));
  }

  private QueueEntry entry(WorkflowDashboardRow row, Map<Long, WorkflowSnapshot> snapshots) {
    var job = row.job();
    var lastActivityAt = row.lastEventAt() == null ? job.getCreatedAt() : row.lastEventAt();
    var state = runtime.readState(job.getId(), job.getOrganizationId()).orElse(null);
    if (state == null) return new QueueEntry(row, lastActivityAt, null, null, null);
    var pinned = snapshots.computeIfAbsent(job.getConfigurationPayloadId(), id -> snapshot(state.snapshot()));
    var section = state.cursor() == null ? null : pinned.sections().stream()
        .filter(candidate -> candidate.occurrenceId().equals(state.cursor().occurrenceId())).findFirst().orElse(null);
    var escalation = job.getStatus() == JobStatus.ESCALATED ? escalation(row, state, pinned, section) : null;
    return new QueueEntry(row, lastActivityAt, section == null ? null : section.sectionKey(),
        section == null ? null : section.displayName(), escalation);
  }

  private Escalation escalation(WorkflowDashboardRow row, JobWorkflowPersistence.State state,
      WorkflowSnapshot pinned, WorkflowSnapshot.Section section) {
    var job = row.job();
    var replayed = JobWorkflowPersistence.replay(new WorkflowRehydration(pinned),
        runtime.readEvents(job.getId(), job.getOrganizationId()), state);
    if (replayed.status() != WorkflowExecution.Status.ESCALATED || replayed.escalationCause() == null)
      throw new IllegalStateException("Inconsistent escalation state");
    var cause = replayed.escalationCause();
    var escalatedAt = events.lastTransitionAt(job.getId()).orElse(job.getCreatedAt());
    if (cause == WorkflowExecution.EscalationCause.SECTION_SCORE || section == null)
      return new Escalation(escalatedAt, cause, null, null);
    var ruleId = state.cursor().ruleId();
    var ruleName = section.rules().stream().filter(rule -> rule.ruleId().equals(ruleId))
        .map(WorkflowSnapshot.Rule::displayName).findFirst().orElse(null);
    return new Escalation(escalatedAt, cause, ruleId, ruleName);
  }

  private WorkflowSnapshot snapshot(String value) {
    try {
      return json.readValue(value, WorkflowSnapshot.class);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("Invalid workflow snapshot", e);
    }
  }
}
