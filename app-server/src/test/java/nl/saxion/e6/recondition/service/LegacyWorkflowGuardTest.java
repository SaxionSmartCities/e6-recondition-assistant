package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ClientErrorException;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.repository.JobDao;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LegacyWorkflowGuardTest {
  @Mock JobDao jobs;
  @InjectMocks JobAuthorization guard;

  @Test void persistedRuntimeIsConflictAndLegacyIsAllowed() {
    var job = mock(Job.class);
    var id = 1L;
    when(job.getId()).thenReturn(id);
    when(jobs.hasWorkflowRuntime(id)).thenReturn(false, true);
    assertDoesNotThrow(() -> guard.requireLegacyJob(job));
    assertEquals(409, assertThrows(ClientErrorException.class, () -> guard.requireLegacyJob(job)).getResponse().getStatus());
  }
}