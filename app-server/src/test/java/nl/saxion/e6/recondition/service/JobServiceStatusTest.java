package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import nl.saxion.e6.recondition.domain.workflow.JobStatusInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobServiceStatusTest {
  @Mock private JobAuthorization authorization;
  @Mock private nl.saxion.e6.recondition.repository.UserDao users;
  @InjectMocks private JobService service;

  @Test
  void returnsAtomicSnapshotAfterAuthorization() throws Exception {
    var config = JobServiceSnapshotTest.configuration();
    var state = ReconditionerTransitions.start("job", config);
    var job = mock(nl.saxion.e6.recondition.domain.entity.Job.class);
    when(job.getCursor()).thenReturn(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(state));
    when(authorization.job("job", false)).thenReturn(job);
    assertEquals(new JobStatusInfo("job", state.status(), state.action().stepKey(), state.completed(), null,
        state.action().currentSectionKey(), state.action().currentSection()), service.getJobStatusInfo("job"));
    var order = inOrder(authorization, job);
    order.verify(authorization).authorizeJob("job", false);
    order.verify(authorization).job("job", false);
    order.verify(job).getCursor();
  }

  @Test
  void deniedAccessDoesNotQueryWorkflow() {
    doThrow(new ForbiddenException()).when(authorization).authorizeJob("job", false);
    assertThrows(ForbiddenException.class, () -> service.getJobStatusInfo("job"));
    verify(authorization, never()).job(anyString(), anyBoolean());
  }

  @Test
  void technicianLookupUsesAuthorizedJobOrganization() {
    var caller = new nl.saxion.e6.recondition.domain.entity.User();
    var job = mock(nl.saxion.e6.recondition.domain.entity.Job.class);
    when(authorization.access(false)).thenReturn(caller);
    when(authorization.job("job", false)).thenReturn(job);
    when(job.getOrganizationId()).thenReturn(42L);
    var technician = new nl.saxion.e6.recondition.domain.entity.User();
    when(users.findActiveTechnicians(42L)).thenReturn(java.util.List.of(technician));
    assertEquals(java.util.List.of(technician), service.getJobTechnicians("job"));
    var order = inOrder(authorization, users);
    order.verify(authorization).authorizeOwner(caller, job);
    order.verify(users).findActiveTechnicians(42L);
  }

  @Test
  void technicianLookupDoesNotQueryAfterAccessDenied() {
    var caller = new nl.saxion.e6.recondition.domain.entity.User();
    var job = mock(nl.saxion.e6.recondition.domain.entity.Job.class);
    when(authorization.access(false)).thenReturn(caller);
    when(authorization.job("job", false)).thenReturn(job);
    doThrow(new ForbiddenException()).when(authorization).authorizeOwner(caller, job);
    assertThrows(ForbiddenException.class, () -> service.getJobTechnicians("job"));
    verifyNoInteractions(users);
  }
}