package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doAnswer;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.api.v1.model.EscalationDecision;
import nl.saxion.e6.recondition.api.v1.model.EscalationResolution;
import nl.saxion.e6.recondition.api.v1.model.StartJobRequest;
import nl.saxion.e6.recondition.api.v1.model.StepSubmission;
import nl.saxion.e6.recondition.mapping.EscalationResolutionMapper;
import nl.saxion.e6.recondition.mapping.StepActionMapper;
import nl.saxion.e6.recondition.service.JobService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;

@ExtendWith(MockitoExtension.class)
class JobsResourceSnapshotMappingTest {
  @Mock private Logger logger;
  @Mock private JobService jobService;
  @Mock private StepActionMapper stepActionMapper;
  @Spy private EscalationResolutionMapper escalationResolutionMapper = Mappers.getMapper(EscalationResolutionMapper.class);
  @InjectMocks private JobsResource resource;

  @Test
  void allFlowsDelegateRequestsToJobService() throws Exception {
    var request = new StartJobRequest(1L, "SN-123");
    request.setOrganizationId(42L);
    try (Response response = resource.startJob(request)) {
      assertEquals(201, response.getStatus());
    }
    try (Response response = resource.submitStepAction("job-1", "key", new StepSubmission("inspect", 1L))) {
      assertEquals(200, response.getStatus());
    }
    var resolution = new EscalationResolution(EscalationDecision.UNLOCK_AND_PROCEED, "ok");
    resolution.setSupervisorId(99L);
    try (Response response = resource.resolveEscalation("job-1", resolution)) {
      assertEquals(200, response.getStatus());
    }

    verify(jobService).startJob(1L, "SN-123", 42L);
    var submission = ArgumentCaptor.forClass(nl.saxion.e6.recondition.domain.workflow.StepSubmission.class);
    verify(jobService).submitStepAction(eq("job-1"), eq("key"), submission.capture());
    assertEquals("inspect", submission.getValue().stepKey());
    assertEquals(1L, submission.getValue().actionRevision());
    var mappedResolution = ArgumentCaptor.forClass(nl.saxion.e6.recondition.domain.workflow.EscalationResolution.class);
    verify(jobService).resolveEscalation(eq("job-1"), mappedResolution.capture());
    assertEquals(99L, mappedResolution.getValue().supervisorId());
    assertEquals("UNLOCK_AND_PROCEED", mappedResolution.getValue().decision());
    assertEquals("ok", mappedResolution.getValue().justificationText());
  }

  @Test
  void invalidConfigurationFromServiceRetainsHttpStatus() throws Exception {
    when(jobService.startJob(1L, "SN-123", null)).thenThrow(new WebApplicationException("Invalid configuration snapshot", 422));
    when(jobService.submitStepAction(eq("job-1"), eq("key"), any()))
        .thenThrow(new WebApplicationException("Invalid configuration snapshot", 422));
    when(jobService.resolveEscalation(eq("job-1"), any()))
        .thenThrow(new WebApplicationException("Invalid configuration snapshot", 422));

    assertEquals(422, org.junit.jupiter.api.Assertions.assertThrows(WebApplicationException.class,
        () -> resource.startJob(new StartJobRequest(1L, "SN-123"))).getResponse().getStatus());
    try (Response response = resource.submitStepAction("job-1", "key", new StepSubmission("inspect", 1L))) {
      assertEquals(422, response.getStatus());
      assertEquals("Invalid configuration snapshot", response.getEntity());
    }
    assertEquals(422, org.junit.jupiter.api.Assertions.assertThrows(WebApplicationException.class,
        () -> resource.resolveEscalation("job-1", new EscalationResolution(EscalationDecision.UNLOCK_AND_PROCEED, "ok")))
        .getResponse().getStatus());
  }

  @Test
  void missingConfigurationFromServiceReturnsNotFound() throws Exception {
    when(jobService.startJob(1L, "SN-123", null))
        .thenThrow(new nl.saxion.e6.recondition.exceptions.NotFoundException("missing snapshot"));
    doAnswer(invocation -> { throw new nl.saxion.e6.recondition.exceptions.NotFoundException("missing snapshot"); })
        .when(jobService).submitStepAction(eq("job-1"), eq("key"), any());
    doAnswer(invocation -> { throw new nl.saxion.e6.recondition.exceptions.NotFoundException("missing snapshot"); })
        .when(jobService).resolveEscalation(eq("job-1"), any());

    try (Response response = resource.startJob(new StartJobRequest(1L, "SN-123"))) {
      assertEquals(404, response.getStatus());
      assertEquals("missing snapshot", response.getEntity());
    }
    try (Response response = resource.submitStepAction("job-1", "key", new StepSubmission("inspect", 1L))) {
      assertEquals(404, response.getStatus());
      assertEquals("missing snapshot", response.getEntity());
    }
    try (Response response = resource.resolveEscalation("job-1",
        new EscalationResolution(EscalationDecision.UNLOCK_AND_PROCEED, "ok"))) {
      assertEquals(404, response.getStatus());
      assertEquals("missing snapshot", response.getEntity());
    }
  }
}
