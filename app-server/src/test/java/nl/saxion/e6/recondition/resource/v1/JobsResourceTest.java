package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ServerErrorException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.util.Collections;
import java.util.List;
import nl.saxion.e6.recondition.api.v1.model.EscalationDecision;
import nl.saxion.e6.recondition.api.v1.model.EscalationQueueItem;
import nl.saxion.e6.recondition.api.v1.model.EscalationResolution;
import nl.saxion.e6.recondition.api.v1.model.JobExecutionState;
import nl.saxion.e6.recondition.api.v1.model.JobExecutionStatus;
import nl.saxion.e6.recondition.api.v1.model.Page;
import nl.saxion.e6.recondition.api.v1.model.StartJobRequest;
import nl.saxion.e6.recondition.api.v1.model.StepAction;
import nl.saxion.e6.recondition.api.v1.model.StepSubmission;
import nl.saxion.e6.recondition.domain.EscalationSummary;
import nl.saxion.e6.recondition.domain.JobSummary;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.mapping.EscalationResolutionMapper;
import nl.saxion.e6.recondition.mapping.EscalationSummaryMapper;
import nl.saxion.e6.recondition.mapping.JobSummaryMapper;
import nl.saxion.e6.recondition.mapping.PageMapper;
import nl.saxion.e6.recondition.mapping.StepActionMapper;
import nl.saxion.e6.recondition.service.JobService;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import nl.saxion.e6.reconditioner.workflow.JobStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;

@ExtendWith(MockitoExtension.class)
class JobsResourceTest {

  @Mock private Logger logger;
  @Mock private JobService jobService;
  @Mock private StepActionMapper stepActionMapper;
  @Mock private JobSummaryMapper jobSummaryMapper;
  @Mock private EscalationSummaryMapper escalationSummaryMapper;
  @Mock private PageMapper pageMapper;
  @Mock private EscalationResolutionMapper escalationResolutionMapper;

  @InjectMocks private JobsResource jobsResource;

  @Test
  void testStartJob_Success() throws Exception {
    StartJobRequest request = new StartJobRequest(1L, "SN-TEST-1234");

    nl.saxion.e6.reconditioner.workflow.StepAction domainAction =
        new nl.saxion.e6.reconditioner.workflow.StepAction(
            "job-1",
            "initial-evidence",
            "Intake Evidence",
            "Take initial photo",
            "PHOTO",
            true,
            true,
            Collections.emptyList(),
            JobStatus.IN_PROGRESS,
            null);
    StepAction apiAction = new StepAction();
    apiAction.setJobId("job-1");
    apiAction.setStepKey("initial-evidence");
    apiAction.setDisplayName("Intake Evidence");

    when(jobService.startJob(1L, "SN-TEST-1234")).thenReturn(domainAction);
    when(stepActionMapper.map(domainAction)).thenReturn(apiAction);

    try (Response response = jobsResource.startJob(request)) {
      assertEquals(Response.Status.CREATED.getStatusCode(), response.getStatus());
      assertNotNull(response.getEntity());
      StepAction action = (StepAction) response.getEntity();
      assertEquals("initial-evidence", action.getStepKey());
      assertEquals("Intake Evidence", action.getDisplayName());
    }
  }

  @Test
  void testStartJob_DeviceTypeNotFound() throws Exception {
    StartJobRequest request = new StartJobRequest(999L, "SN-UNKNOWN");
    when(jobService.startJob(999L, "SN-UNKNOWN"))
        .thenThrow(new NotFoundException("Device type not found: 999"));

    WebApplicationException exception =
        assertThrows(WebApplicationException.class, () -> jobsResource.startJob(request));
    assertNotNull(exception.getCause());
    assertTrue(exception.getCause() instanceof NotFoundException);
  }

  @Test
  void testStartJob_BadRequest() {
    try (Response response1 = jobsResource.startJob(null)) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response1.getStatus());
    }

    try (Response response2 = jobsResource.startJob(new StartJobRequest(null, "SN-123"))) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response2.getStatus());
    }

    try (Response response3 = jobsResource.startJob(new StartJobRequest(1L, ""))) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response3.getStatus());
    }

    try (Response response4 = jobsResource.startJob(new StartJobRequest(1L, "   "))) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response4.getStatus());
    }
  }

  @Test
  void testStartJob_ServerError() throws Exception {
    StartJobRequest request = new StartJobRequest(1L, "SN-123");
    when(jobService.startJob(1L, "SN-123")).thenThrow(new RuntimeException("Unexpected error"));

    assertThrows(ServerErrorException.class, () -> jobsResource.startJob(request));
  }

  @Test
  void testSubmitStepAction_Success() {
    String jobId = "job-123";
    StepSubmission submission = new StepSubmission("initial-evidence");
    submission.setOperatorId(42L);
    submission.setAssetReferences(List.of("http://storage/photo.jpg"));

    nl.saxion.e6.reconditioner.workflow.StepAction nextDomainAction =
        new nl.saxion.e6.reconditioner.workflow.StepAction(
            jobId,
            "safety-gate",
            "Safety Gate",
            "Complete safety questions",
            "SAFETY_GATE",
            true,
            false,
            Collections.emptyList(),
            JobStatus.IN_PROGRESS,
            null);
    StepAction apiAction = new StepAction();
    apiAction.setJobId(jobId);
    apiAction.setStepKey("safety-gate");

    when(jobService.submitStepAction(
            eq(jobId), any(nl.saxion.e6.reconditioner.workflow.StepSubmission.class)))
        .thenReturn(nextDomainAction);
    when(stepActionMapper.map(nextDomainAction)).thenReturn(apiAction);

    try (Response response = jobsResource.submitStepAction(jobId, null, submission)) {
      assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
      StepAction action = (StepAction) response.getEntity();
      assertEquals("safety-gate", action.getStepKey());
    }
  }

  @Test
  void testSubmitStepAction_BadRequest() {
    try (Response response1 =
        jobsResource.submitStepAction(null, null, new StepSubmission("step-1"))) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response1.getStatus());
    }

    try (Response response2 = jobsResource.submitStepAction("job-1", null, null)) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response2.getStatus());
    }

    try (Response response3 =
        jobsResource.submitStepAction("job-1", null, new StepSubmission(null))) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response3.getStatus());
    }
  }

  @Test
  void testSubmitStepAction_IllegalArgumentException() {
    String jobId = "job-123";
    StepSubmission submission = new StepSubmission("step-1");
    when(jobService.submitStepAction(
            eq(jobId), any(nl.saxion.e6.reconditioner.workflow.StepSubmission.class)))
        .thenThrow(new IllegalArgumentException("Invalid argument"));

    assertThrows(
        BadRequestException.class, () -> jobsResource.submitStepAction(jobId, null, submission));
  }

  @Test
  void testSubmitStepAction_ServerError() {
    String jobId = "job-123";
    StepSubmission submission = new StepSubmission("step-1");
    when(jobService.submitStepAction(
            eq(jobId), any(nl.saxion.e6.reconditioner.workflow.StepSubmission.class)))
        .thenThrow(new RuntimeException("Server error"));

    assertThrows(
        ServerErrorException.class, () -> jobsResource.submitStepAction(jobId, null, submission));
  }

  @Test
  void testGetCurrentAction_Success() {
    String jobId = "job-123";
    nl.saxion.e6.reconditioner.workflow.StepAction domainAction =
        new nl.saxion.e6.reconditioner.workflow.StepAction(
            jobId,
            "visual-inspection",
            "Visual Inspection",
            "Inspect hardware",
            "INSPECTION_POINT",
            true,
            false,
            Collections.emptyList(),
            JobStatus.IN_PROGRESS,
            null);
    StepAction apiAction = new StepAction();
    apiAction.setJobId(jobId);
    apiAction.setStepKey("visual-inspection");

    when(jobService.getCurrentStepAction(jobId)).thenReturn(domainAction);
    when(stepActionMapper.map(domainAction)).thenReturn(apiAction);

    Response response = jobsResource.getCurrentAction(jobId);

    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    StepAction action = (StepAction) response.getEntity();
    assertEquals("visual-inspection", action.getStepKey());
  }

  @Test
  void testGetCurrentAction_BadRequest() {
    try (Response response1 = jobsResource.getCurrentAction(null)) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response1.getStatus());
    }
    try (Response response2 = jobsResource.getCurrentAction("")) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response2.getStatus());
    }
    try (Response response3 = jobsResource.getCurrentAction("   ")) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response3.getStatus());
    }
  }

  @Test
  void testGetCurrentAction_NotFound() {
    String jobId = "job-123";
    when(jobService.getCurrentStepAction(jobId)).thenReturn(null);

    assertThrows(ServerErrorException.class, () -> jobsResource.getCurrentAction(jobId));
  }

  @Test
  void testGetJobStatus_Success() {
    String jobId = "job-123";
    nl.saxion.e6.reconditioner.workflow.JobStatusInfo info =
        new nl.saxion.e6.reconditioner.workflow.JobStatusInfo(
            jobId, JobStatus.IN_PROGRESS, "safety-gate", 0, null);

    when(jobService.getJobStatusInfo(jobId)).thenReturn(info);

    Response response = jobsResource.getJobStatus(jobId);

    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
  }

  @Test
  void testGetJobStatus_BadRequest() {
    try (Response response1 = jobsResource.getJobStatus(null)) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response1.getStatus());
    }
    try (Response response2 = jobsResource.getJobStatus("")) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response2.getStatus());
    }
    try (Response response3 = jobsResource.getJobStatus("   ")) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response3.getStatus());
    }
  }

  @Test
  void testGetJobStatus_ServerError() {
    String jobId = "job-123";
    when(jobService.getJobStatusInfo(jobId)).thenThrow(new RuntimeException("DB error"));

    assertThrows(ServerErrorException.class, () -> jobsResource.getJobStatus(jobId));
  }

  @Test
  void testResolveEscalation_Success() {
    String jobId = "job-123";
    EscalationResolution resolution =
        new EscalationResolution(
            EscalationDecision.UNLOCK_AND_PROCEED, "Secondary safety check passed");
    resolution.setSupervisorId(99L);

    nl.saxion.e6.reconditioner.workflow.EscalationResolution domainResolution =
        new nl.saxion.e6.reconditioner.workflow.EscalationResolution(
            99L,
            "UNLOCK_AND_PROCEED",
            "Secondary safety check passed");

    nl.saxion.e6.reconditioner.workflow.StepAction updatedDomainAction =
        new nl.saxion.e6.reconditioner.workflow.StepAction(
            jobId,
            "visual-inspection",
            "Visual Inspection",
            "Continue inspection",
            "INSPECTION_POINT",
            true,
            false,
            Collections.emptyList(),
            JobStatus.IN_PROGRESS,
            null);
    StepAction apiAction = new StepAction();
    apiAction.setJobId(jobId);
    apiAction.setStepKey("visual-inspection");

    when(escalationResolutionMapper.map(resolution)).thenReturn(domainResolution);
    when(jobService.resolveEscalation(jobId, domainResolution)).thenReturn(updatedDomainAction);
    when(stepActionMapper.map(updatedDomainAction)).thenReturn(apiAction);

    try (Response response = jobsResource.resolveEscalation(jobId, resolution)) {
      assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
      StepAction action = (StepAction) response.getEntity();
      assertEquals("visual-inspection", action.getStepKey());
    }
  }

  @Test
  void testResolveEscalation_BadRequest() {
    try (Response response1 = jobsResource.resolveEscalation(null, null)) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response1.getStatus());
    }
    try (Response response2 = jobsResource.resolveEscalation("job-1", null)) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response2.getStatus());
    }
    try (Response response3 =
        jobsResource.resolveEscalation("job-1", new EscalationResolution(null, "Notes"))) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response3.getStatus());
    }
  }

  @Test
  void testResolveEscalation_ServerError() {
    String jobId = "job-123";
    EscalationResolution resolution =
        new EscalationResolution(
            EscalationDecision.UNLOCK_AND_PROCEED, "Secondary safety check passed");
    nl.saxion.e6.reconditioner.workflow.EscalationResolution domainResolution =
        new nl.saxion.e6.reconditioner.workflow.EscalationResolution(
            null,
            "UNLOCK_AND_PROCEED",
            "Secondary safety check passed");

    when(escalationResolutionMapper.map(resolution)).thenReturn(domainResolution);
    when(jobService.resolveEscalation(jobId, domainResolution))
        .thenThrow(new RuntimeException("Error"));

    assertThrows(
        ServerErrorException.class, () -> jobsResource.resolveEscalation(jobId, resolution));
  }

  @Test
  void testListEscalations_Success() {
    EscalationSummary summary = new EscalationSummary();
    summary.setJobId("job-esc-1");
    List<EscalationSummary> summaries = List.of(summary);

    EscalationQueueItem item = new EscalationQueueItem();
    item.setJobId("job-esc-1");
    PagedResult<EscalationSummary> result = new PagedResult<>(summaries, 10, 0, 1L);
    Page apiPage = new Page();
    apiPage.setData(List.of(item));
    apiPage.setTotalCount(1);

    when(jobService.listEscalations(any(JobFilter.class), any(Cursor.class)))
        .thenReturn(result);
    when(pageMapper.mapEscalationSummaryPage(result)).thenReturn(apiPage);

    try (Response response = jobsResource.listEscalations(JobExecutionState.ALL, 42L, 10L, 0, 10)) {
      assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
      Page page = (Page) response.getEntity();
      assertEquals(1, page.getTotalCount());
      assertEquals("job-esc-1", ((EscalationQueueItem) page.getData().get(0)).getJobId());
    }
    ArgumentCaptor<JobFilter> filter = ArgumentCaptor.forClass(JobFilter.class);
    verify(jobService).listEscalations(filter.capture(), any(Cursor.class));
    assertNull(filter.getValue().getExecutionStatus());
    assertEquals(42L, filter.getValue().getOperatorId());
    assertEquals(10L, filter.getValue().getOrganizationId());
  }

  @Test
  void testListEscalations_ServerError() {
    when(jobService.listEscalations(any(JobFilter.class), any(Cursor.class)))
        .thenThrow(new RuntimeException("Error"));

    assertThrows(ServerErrorException.class, () -> jobsResource.listEscalations(null, null, null, null, null));
  }

  @Test
  void testListJobs_PaginationAndFilter() {
    JobSummary jobSummary = new JobSummary();
    jobSummary.setJobId("job-100");
    PagedResult<JobSummary> pagedResult = new PagedResult<>(List.of(jobSummary), 10, 0, 1L);

    Page apiResponse = new Page();
    apiResponse.setTotalCount(1);
    nl.saxion.e6.recondition.api.v1.model.JobQueueItem apiItem =
        new nl.saxion.e6.recondition.api.v1.model.JobQueueItem();
    apiItem.setJobId("job-100");
    apiResponse.setData(List.of(apiItem));

    when(jobService.listJobs(any(JobFilter.class), any(Cursor.class))).thenReturn(pagedResult);
    when(pageMapper.mapJobSummaryPage(pagedResult)).thenReturn(apiResponse);

    try (Response response = jobsResource.listJobs(
        List.of(JobExecutionStatus.RUNNING, JobExecutionStatus.PAUSED),
        List.of(nl.saxion.e6.recondition.api.v1.model.JobStatus.INTAKE,
            nl.saxion.e6.recondition.api.v1.model.JobStatus.IN_PROGRESS),
        JobExecutionState.ALL, 1L, 2L, 0, 10)) {
      assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
      Page body = (Page) response.getEntity();
      assertEquals(1, body.getTotalCount());
      assertEquals(1, body.getData().size());
    }
    ArgumentCaptor<JobFilter> filter = ArgumentCaptor.forClass(JobFilter.class);
    verify(jobService).listJobs(filter.capture(), any(Cursor.class));
    assertEquals(List.of(nl.saxion.e6.recondition.domain.JobExecutionStatus.RUNNING,
        nl.saxion.e6.recondition.domain.JobExecutionStatus.PAUSED), filter.getValue().getExecutionStatus());
    assertEquals(List.of(JobStatus.INTAKE, JobStatus.IN_PROGRESS), filter.getValue().getStatus());
  }

  @Test
  void testListJobs_ServerError() {
    when(jobService.listJobs(any(JobFilter.class), any(Cursor.class)))
        .thenThrow(new RuntimeException("Error"));

    assertThrows(
        ServerErrorException.class, () -> jobsResource.listJobs(null, null, null, null, null, 0, 10));
  }
}
