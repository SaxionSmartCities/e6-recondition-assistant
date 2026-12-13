package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.BadRequestException;
import java.time.OffsetDateTime;
import java.util.List;
import nl.saxion.e6.recondition.JobFixtures;
import nl.saxion.e6.recondition.api.v1.model.WorkflowDashboardEscalation;
import nl.saxion.e6.recondition.api.v1.model.WorkflowDashboardJob;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.projection.WorkflowDashboardRow;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.service.WorkflowDashboardService;
import org.junit.jupiter.api.Test;

class WorkflowDashboardResourceTest {
  private static final OffsetDateTime CREATED = OffsetDateTime.parse("2025-01-01T10:00:00Z");
  private static final OffsetDateTime LATER = OffsetDateTime.parse("2025-01-01T10:30:00Z");

  @Test
  void mapsQueueEntryIncludingEscalation() {
    var resource = new WorkflowDashboardResource();
    resource.service = mock(WorkflowDashboardService.class);
    var job = JobFixtures.job(42L, 1, 2, 3, 4, "ESCALATED", CREATED);
    var row = new WorkflowDashboardRow(job, new Device(1, "serial", 5), 204L, "Operator", LATER);
    var escalation = new WorkflowDashboardService.Escalation(LATER, WorkflowExecution.EscalationCause.RULE_FAILURE,
        "gate", "Mains cable intact");
    when(resource.service.queue("escalated", 0, 25)).thenReturn(List.of(
        new WorkflowDashboardService.QueueEntry(row, LATER, "safety", "Safety", escalation)));
    var result = (WorkflowDashboardJob) ((List<?>) resource.getWorkflowQueue("escalated", null, null).getEntity()).getFirst();
    assertEquals(42L, result.getJobId());
    assertEquals(1L, result.getOrganizationId());
    assertEquals("ESCALATED", result.getStatus());
    assertEquals(CREATED, result.getCreatedAt());
    assertEquals(LATER, result.getLastActivityAt());
    assertEquals("serial", result.getDeviceIdentifier());
    assertEquals(5L, result.getDeviceTypeId());
    assertEquals(204L, result.getDeviceFamilyId());
    assertEquals("Operator", result.getOperatorDisplayName());
    assertEquals("safety", result.getCurrentSectionKey());
    assertEquals("Safety", result.getCurrentSectionName());
    assertEquals(0L, result.getRevision());
    assertEquals(WorkflowDashboardEscalation.CauseEnum.RULE_FAILURE, result.getEscalation().getCause());
    assertEquals(LATER, result.getEscalation().getEscalatedAt());
    assertEquals("gate", result.getEscalation().getRuleId());
    assertEquals("Mains cable intact", result.getEscalation().getRuleDisplayName());
  }

  @Test
  void openJobHasNoEscalation() {
    var resource = new WorkflowDashboardResource();
    resource.service = mock(WorkflowDashboardService.class);
    var row = new WorkflowDashboardRow(JobFixtures.job(42L, 1, 2, 3, 4, "IN_PROGRESS", CREATED),
        new Device(1, "serial", 5), null, null, null);
    when(resource.service.queue("active", 0, 25)).thenReturn(List.of(
        new WorkflowDashboardService.QueueEntry(row, CREATED, null, null, null)));
    var result = (WorkflowDashboardJob) ((List<?>) resource.getWorkflowQueue("active", null, null).getEntity()).getFirst();
    assertNull(result.getEscalation());
    assertNull(result.getDeviceFamilyId());
    assertNull(result.getCurrentSectionName());
  }

  @Test
  void invalidRequestIsBadRequest() {
    var resource = new WorkflowDashboardResource();
    resource.service = mock(WorkflowDashboardService.class);
    when(resource.service.queue(null, 0, 25)).thenThrow(new IllegalArgumentException("invalid"));
    assertThrows(BadRequestException.class, () -> resource.getWorkflowQueue(null, null, null));
  }
}
