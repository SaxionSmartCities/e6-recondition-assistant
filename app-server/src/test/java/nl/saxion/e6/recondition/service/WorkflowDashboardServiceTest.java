package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.ws.rs.ForbiddenException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import nl.saxion.e6.recondition.JobFixtures;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.RuleType;
import nl.saxion.e6.recondition.domain.WorkflowPhaseType;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.projection.WorkflowDashboardRow;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.JobWorkflowEventDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorkflowDashboardServiceTest {
  private static final WorkflowCursor GATE = new WorkflowCursor("safety-1", "gate");
  private static final WorkflowCursor SCORE = new WorkflowCursor("inspect-1", "score");
  private static final WorkflowInvalidation NONE = new WorkflowInvalidation(List.of());
  private static final OffsetDateTime CREATED = OffsetDateTime.parse("2025-01-01T10:00:00Z");
  private static final OffsetDateTime ESCALATED_AT = OffsetDateTime.parse("2025-01-01T10:30:00Z");

  private final WorkflowDashboardService service = new WorkflowDashboardService();
  private final User actor = new User();
  private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
      .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

  @BeforeEach
  void setup() {
    service.authorization = mock(JobAuthorization.class);
    service.jobs = mock(JobDao.class);
    service.runtime = mock(JobWorkflowPersistence.class);
    service.events = mock(JobWorkflowEventDao.class);
    service.json = json;
    var org = new Organization(); org.setId(7L);
    actor.setId(3L); actor.setOrganization(org);
    when(service.authorization.access(false)).thenReturn(actor);
  }

  @Test
  void operatorIsAssignedOnlyAndStatsUseIdenticalScope() {
    service.queue("active", 5, 10);
    service.stats();
    verify(service.jobs).dashboardQueue(7L, 3L, "active", 5, 10);
    for (String view : new String[] {"active", "escalated", "completed"})
      verify(service.jobs).dashboardCount(7L, 3L, view);
  }

  @Test
  void elevatedRolesSeeOrganizationAndAdministratorSeesAll() {
    when(service.authorization.hasVerifiedRole(actor, "technician")).thenReturn(true);
    service.queue("escalated", 0, 25);
    verify(service.jobs).dashboardQueue(7L, null, "escalated", 0, 25);
    when(service.authorization.hasVerifiedRole(actor, "administrator")).thenReturn(true);
    service.stats();
    verify(service.jobs).dashboardCount(null, null, "completed");
  }

  @Test
  void invalidInputsAndUnverifiedIdentityCannotQuery() {
    assertThrows(IllegalArgumentException.class, () -> service.queue(null, 0, 25));
    assertThrows(IllegalArgumentException.class, () -> service.queue("all", 0, 25));
    assertThrows(IllegalArgumentException.class, () -> service.queue("active", -1, 25));
    assertThrows(IllegalArgumentException.class, () -> service.queue("active", 0, 101));
    when(service.authorization.access(false)).thenThrow(new ForbiddenException());
    assertThrows(ForbiddenException.class, service::stats);
    verifyNoInteractions(service.jobs);
  }

  @Test
  void openJobReportsPinnedSectionAndLatestActivity() throws Exception {
    var later = OffsetDateTime.parse("2025-01-01T11:00:00Z");
    var row = row(1L, "IN_PROGRESS", later);
    stub(row, WorkflowLifecycle.IN_PROGRESS, SCORE, List.of(start(), answer(2, GATE, WorkflowOutcome.Answer.PASS)));
    var entry = service.queue("active", 0, 25).getFirst();
    assertSame(row, entry.row());
    assertEquals(later, entry.lastActivityAt());
    assertEquals("inspection", entry.sectionKey());
    assertEquals("Inspection", entry.sectionName());
    assertNull(entry.escalation());
    verify(service.runtime, never()).readEvents(anyLong(), anyLong());
  }

  @Test
  void jobWithoutRuntimeStateOrEventsFallsBackToCreationTime() {
    var row = row(1L, "IN_PROGRESS", null);
    when(service.jobs.dashboardQueue(7L, 3L, "active", 0, 25)).thenReturn(List.of(row));
    when(service.runtime.readState(1L, 7L)).thenReturn(Optional.empty());
    var entry = service.queue("active", 0, 25).getFirst();
    assertEquals(CREATED, entry.lastActivityAt());
    assertNull(entry.sectionKey());
    assertNull(entry.escalation());
  }

  @Test
  void safetyGateFailureNamesTheFailedRule() throws Exception {
    var row = row(1L, "ESCALATED", ESCALATED_AT);
    stub(row, WorkflowLifecycle.ESCALATED, GATE, List.of(start(), answer(2, GATE, WorkflowOutcome.Answer.FAIL)));
    var escalation = service.queue("active", 0, 25).getFirst().escalation();
    assertEquals(WorkflowExecution.EscalationCause.RULE_FAILURE, escalation.cause());
    assertEquals(ESCALATED_AT, escalation.escalatedAt());
    assertEquals("gate", escalation.ruleId());
    assertEquals("Mains cable intact", escalation.ruleDisplayName());
  }

  @Test
  void techReviewNamesTheRuleWhereReviewWasRequested() throws Exception {
    var row = row(1L, "ESCALATED", ESCALATED_AT);
    stub(row, WorkflowLifecycle.ESCALATED, GATE, List.of(start(),
        new JobWorkflowPersistence.Event(2, "TECH_REVIEW", List.of(), NONE, null, GATE)));
    var escalation = service.queue("active", 0, 25).getFirst().escalation();
    assertEquals(WorkflowExecution.EscalationCause.TECH_REVIEW, escalation.cause());
    assertEquals("gate", escalation.ruleId());
  }

  @Test
  void sectionScoreEscalationHasNoSingleRule() throws Exception {
    var row = row(1L, "ESCALATED", ESCALATED_AT);
    stub(row, WorkflowLifecycle.ESCALATED, SCORE, List.of(start(), answer(2, GATE, WorkflowOutcome.Answer.PASS),
        answer(3, SCORE, WorkflowOutcome.Answer.FAIL)));
    var entry = service.queue("active", 0, 25).getFirst();
    assertEquals(WorkflowExecution.EscalationCause.SECTION_SCORE, entry.escalation().cause());
    assertNull(entry.escalation().ruleId());
    assertNull(entry.escalation().ruleDisplayName());
    assertEquals("Inspection", entry.sectionName());
  }

  @Test
  void escalatedStatusWithoutEscalatedHistoryIsInconsistent() throws Exception {
    var row = row(1L, "ESCALATED", ESCALATED_AT);
    stub(row, WorkflowLifecycle.IN_PROGRESS, SCORE, List.of(start(), answer(2, GATE, WorkflowOutcome.Answer.PASS)));
    assertThrows(IllegalStateException.class, () -> service.queue("active", 0, 25));
  }

  @Test
  void invalidSnapshotIsReported() {
    var row = row(1L, "IN_PROGRESS", null);
    when(service.jobs.dashboardQueue(7L, 3L, "active", 0, 25)).thenReturn(List.of(row));
    when(service.runtime.readState(1L, 7L)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State("not json", WorkflowLifecycle.IN_PROGRESS, SCORE, 1)));
    assertThrows(IllegalStateException.class, () -> service.queue("active", 0, 25));
  }

  private WorkflowDashboardRow row(long id, String status, OffsetDateTime lastEventAt) {
    var job = JobFixtures.job(id, 7, 11, 3, 13, status, CREATED);
    return new WorkflowDashboardRow(job, new Device(7, "serial", 5), 204L, "Operator", lastEventAt);
  }

  private void stub(WorkflowDashboardRow row, WorkflowLifecycle lifecycle, WorkflowCursor cursor,
      List<JobWorkflowPersistence.Event> history) throws Exception {
    long id = row.job().getId();
    when(service.jobs.dashboardQueue(7L, 3L, "active", 0, 25)).thenReturn(List.of(row));
    when(service.runtime.readState(id, 7L)).thenReturn(Optional.of(
        new JobWorkflowPersistence.State(json.writeValueAsString(snapshot()), lifecycle, cursor, history.size())));
    when(service.runtime.readEvents(id, 7L)).thenReturn(history);
    when(service.events.lastTransitionAt(id)).thenReturn(Optional.of(ESCALATED_AT));
  }

  private static JobWorkflowPersistence.Event start() {
    return new JobWorkflowPersistence.Event(1, "START", List.of(), NONE);
  }

  private static JobWorkflowPersistence.Event answer(long id, WorkflowCursor cursor, WorkflowOutcome.Answer answer) {
    return new JobWorkflowPersistence.Event(id, "ANSWER", List.of(new WorkflowOutcome(cursor, answer)), NONE);
  }

  private static WorkflowSnapshot snapshot() {
    var gate = new WorkflowSnapshot.Rule("gate", RuleType.SAFETY_GATE, "Mains cable intact", null, null,
        WorkflowSnapshot.HazardousAnswer.NO, WorkflowSnapshot.EscalationPriority.NORMAL);
    var score = new WorkflowSnapshot.Rule("score", RuleType.INSPECTION_POINT, "Housing", null, BigDecimal.ONE,
        null, null);
    var safety = new WorkflowSnapshot.Section("safety-1", "safety", "Safety", WorkflowPhaseType.SAFETY_CHECK,
        List.of(gate), null, null, true);
    var inspection = new WorkflowSnapshot.Section("inspect-1", "inspection", "Inspection", WorkflowPhaseType.INSPECTION,
        List.of(score), BigDecimal.ZERO, BigDecimal.valueOf(5), false);
    var source = new WorkflowSnapshot.SourceConfiguration(1L, 1, ConfigVersionStateType.PUBLISHED,
        new WorkflowSnapshot.SourceConfigurationSet(1L, "Source", ConfigSetScopeType.ORGANIZATION));
    return new WorkflowSnapshot(3, List.of(source), List.of(safety, inspection), Map.of(), false, false);
  }
}
