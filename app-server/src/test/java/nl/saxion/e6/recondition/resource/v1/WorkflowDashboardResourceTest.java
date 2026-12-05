package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.BadRequestException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.api.v1.model.WorkflowDashboardJob;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.service.WorkflowDashboardService;
import org.junit.jupiter.api.Test;

class WorkflowDashboardResourceTest {
  @Test
  void mapsPersistedDetailsAndDefaults() {
    var resource = new WorkflowDashboardResource();
    resource.service = mock(WorkflowDashboardService.class);
    var job = new Job(UUID.randomUUID(), 1, 2, 3, 4, "ESCALATED", OffsetDateTime.now());
    job.setEscalationContext("URGENT");
    var device = new Device(1, "serial", 5);
    when(resource.service.queue("escalated", 0, 25)).thenReturn(java.util.Collections.singletonList(new Object[] {job, device}));
    var response = resource.getWorkflowQueue("escalated", null, null);
    var result = (WorkflowDashboardJob) ((List<?>) response.getEntity()).getFirst();
    assertEquals(job.getId(), result.getJobId());
    assertEquals("serial", result.getDeviceIdentifier());
    assertEquals("URGENT", result.getEscalationPriority());
  }

  @Test
  void invalidRequestIsBadRequest() {
    var resource = new WorkflowDashboardResource();
    resource.service = mock(WorkflowDashboardService.class);
    when(resource.service.queue(null, 0, 25)).thenThrow(new IllegalArgumentException("invalid"));
    assertThrows(BadRequestException.class, () -> resource.getWorkflowQueue(null, null, null));
  }
}