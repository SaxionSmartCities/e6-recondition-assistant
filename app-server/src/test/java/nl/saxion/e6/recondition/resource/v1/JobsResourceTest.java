package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ServerErrorException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import nl.saxion.e6.recondition.api.v1.model.EscalationDecision;
import nl.saxion.e6.recondition.api.v1.model.EscalationQueueItem;
import nl.saxion.e6.recondition.api.v1.model.EscalationResolution;
import nl.saxion.e6.recondition.api.v1.model.JobExecutionState;
import nl.saxion.e6.recondition.api.v1.model.Page;
import nl.saxion.e6.recondition.api.v1.model.StartJobRequest;
import nl.saxion.e6.recondition.api.v1.model.StepAction;
import nl.saxion.e6.recondition.api.v1.model.StepSubmission;
import nl.saxion.e6.recondition.domain.projection.EscalationSummary;
import nl.saxion.e6.recondition.domain.projection.JobSummary;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.mapping.EscalationResolutionMapper;
import nl.saxion.e6.recondition.mapping.EscalationSummaryMapper;
import nl.saxion.e6.recondition.mapping.JobSummaryMapper;
import nl.saxion.e6.recondition.mapping.PageMapper;
import nl.saxion.e6.recondition.mapping.StepActionMapper;
import nl.saxion.e6.recondition.service.JobService;
import nl.saxion.e6.recondition.domain.workflow.JobStatusInfo;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import nl.saxion.e6.recondition.domain.JobStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mapstruct.factory.Mappers;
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

    nl.saxion.e6.recondition.domain.workflow.StepAction domainAction =
        new nl.saxion.e6.recondition.domain.workflow.StepAction(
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

    request.setOrganizationId(42L);
    when(jobService.startJob(1L, "SN-TEST-1234", 42L)).thenReturn(domainAction);
    when(stepActionMapper.map(domainAction)).thenReturn(apiAction);

    try (Response response = jobsResource.startJob(request)) {
      assertEquals(Response.Status.CREATED.getStatusCode(), response.getStatus());
      assertNotNull(response.getEntity());
      StepAction action = (StepAction) response.getEntity();
      assertEquals("initial-evidence", action.getStepKey());
      assertEquals("Intake Evidence", action.getDisplayName());
    }
    verify(jobService).startJob(1L, "SN-TEST-1234", 42L);
  }

  @Test
  void testStartJob_DeviceTypeNotFound() throws Exception {
    StartJobRequest request = new StartJobRequest(999L, "SN-UNKNOWN");
    when(jobService.startJob(999L, "SN-UNKNOWN", null))
        .thenThrow(new NotFoundException("Device type not found: 999"));

    try (Response response = jobsResource.startJob(request)) {
      assertEquals(404, response.getStatus());
    }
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
    when(jobService.startJob(1L, "SN-123", null)).thenThrow(new RuntimeException("Unexpected error"));

    assertThrows(ServerErrorException.class, () -> jobsResource.startJob(request));
  }

  @Test
  void startupUncertaintyReturnsJobId() throws Exception {
    when(jobService.startJob(1L, "SN-123", null))
        .thenThrow(new nl.saxion.e6.recondition.service.JobStartupException(
            "job-123", "START_UNCERTAIN", "Job may exist", true));
    try (Response response = jobsResource.startJob(new StartJobRequest(1L, "SN-123"))) {
      assertEquals(504, response.getStatus());
      assertEquals("job-123", ((java.util.Map<?, ?>) response.getEntity()).get("jobId"));
    }
  }

  @Test
  void startupConfigurationFailuresAreExplicit() throws Exception {
    when(jobService.startJob(1L, "SN-123", null))
        .thenThrow(new nl.saxion.e6.recondition.service.JobStartupException(
            "job-123", "MissingConfiguration", "Missing", false))
        .thenThrow(new nl.saxion.e6.recondition.service.JobStartupException(
            "job-123", "InvalidConfiguration", "Unsupported", false));
    try (Response response = jobsResource.startJob(new StartJobRequest(1L, "SN-123"))) {
      assertEquals(404, response.getStatus());
      assertEquals("MissingConfiguration", ((java.util.Map<?, ?>) response.getEntity()).get("code"));
    }
    try (Response response = jobsResource.startJob(new StartJobRequest(1L, "SN-123"))) {
      assertEquals(422, response.getStatus());
      assertEquals("InvalidConfiguration", ((java.util.Map<?, ?>) response.getEntity()).get("code"));
    }
  }

  @Test
  void unauthorizedOperationsReturnForbidden() throws Exception {
    when(jobService.startJob(1L, "SN-123", null)).thenThrow(new jakarta.ws.rs.ForbiddenException());
    assertEquals(403, assertThrows(WebApplicationException.class,
        () -> jobsResource.startJob(new StartJobRequest(1L, "SN-123"))).getResponse().getStatus());
    when(jobService.submitStepAction(eq("job-1"), eq("key"), any()))
        .thenThrow(new jakarta.ws.rs.ForbiddenException());
    try (Response response = jobsResource.submitStepAction("job-1", "key", new StepSubmission("step", 1L))) {
      assertEquals(403, response.getStatus());
    }
    when(jobService.resolveEscalation(eq("job-1"), any()))
        .thenThrow(new jakarta.ws.rs.ForbiddenException());
    var resolution = new EscalationResolution(EscalationDecision.UNLOCK_AND_PROCEED, "ok");
    when(escalationResolutionMapper.map(resolution)).thenReturn(
        new nl.saxion.e6.recondition.domain.workflow.EscalationResolution(null, "UNLOCK_AND_PROCEED", "ok"));
    assertEquals(403, assertThrows(WebApplicationException.class,
        () -> jobsResource.resolveEscalation("job-1", resolution)).getResponse().getStatus());
  }

  @Test
  void testSubmitStepAction_Success() throws Exception {
    String jobId = "job-123";
    StepSubmission submission = new StepSubmission("initial-evidence", 7L);
    submission.setOperatorId(42L);
    submission.setAssetReferences(List.of("http://storage/photo.jpg"));

    nl.saxion.e6.recondition.domain.workflow.StepAction nextDomainAction =
        new nl.saxion.e6.recondition.domain.workflow.StepAction(
            jobId,
            "safety-gate",
            "Safety Gate",
            "Complete safety questions",
            "SAFETY_GATE",
            true,
            false,
            Collections.emptyList(),
            JobStatus.IN_PROGRESS,
            null,
            8L);
    StepAction apiAction = new StepAction();
    apiAction.setJobId(jobId);
    apiAction.setStepKey("safety-gate");
    apiAction.setActionRevision(8L);

    when(jobService.submitStepAction(
            eq(jobId), eq("retry-key-1"), any(nl.saxion.e6.recondition.domain.workflow.StepSubmission.class)))
        .thenReturn(nextDomainAction);
    when(stepActionMapper.map(nextDomainAction)).thenReturn(apiAction);

    try (Response response = jobsResource.submitStepAction(jobId, "retry-key-1", submission)) {
      assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
      StepAction action = (StepAction) response.getEntity();
      assertEquals("safety-gate", action.getStepKey());
      assertEquals(8L, action.getActionRevision());
    }
    ArgumentCaptor<nl.saxion.e6.recondition.domain.workflow.StepSubmission> captor =
        ArgumentCaptor.forClass(nl.saxion.e6.recondition.domain.workflow.StepSubmission.class);
    verify(jobService).submitStepAction(eq(jobId), eq("retry-key-1"), captor.capture());
    var domainSubmission = captor.getValue();
    assertEquals(7L, domainSubmission.actionRevision());
    assertEquals(42L, domainSubmission.operatorId());
    assertEquals(List.of("http://storage/photo.jpg"), domainSubmission.assetReferences());
  }

  @Test
  void testSubmitStepAction_RequiresIdempotencyKeyAndRevision() {
    StepSubmission valid = new StepSubmission("step-1", 1L);
    StepSubmission missingRevision = new StepSubmission("step-1", null);

    for (String key : Arrays.asList(null, "", "   ")) {
      try (Response response = jobsResource.submitStepAction("job-1", key, valid)) {
        assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
      }
    }
    try (Response response = jobsResource.submitStepAction("job-1", "retry-key", missingRevision)) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
    }
    verifyNoInteractions(jobService);
  }

  @Test
  void testStepActionMapper_MapsRevision() {
    var domainAction =
        new nl.saxion.e6.recondition.domain.workflow.StepAction(
            "job-1", "step-1", "Step", "Instructions", "PHOTO", true, false,
            Collections.emptyList(), JobStatus.IN_PROGRESS, null, 17L);

    StepAction action = Mappers.getMapper(StepActionMapper.class).map(domainAction);

    assertEquals(17L, action.getActionRevision());
  }

  @Test
  void testSubmitStepAction_BadRequest() {
    StepSubmission valid = new StepSubmission("step-1", 1L);
    StepSubmission missingStep = new StepSubmission(null, 1L);
    try (Response response1 =
        jobsResource.submitStepAction(null, "retry-key", valid)) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response1.getStatus());
    }

    try (Response response2 = jobsResource.submitStepAction("job-1", "retry-key", null)) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response2.getStatus());
    }

    try (Response response3 =
        jobsResource.submitStepAction("job-1", "retry-key", missingStep)) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response3.getStatus());
    }
    verifyNoInteractions(jobService);
  }

  @Test
  void testSubmitStepAction_ClientBadRequest() throws Exception {
    String jobId = "job-123";
    StepSubmission submission = new StepSubmission("step-1", 1L);
    when(jobService.submitStepAction(
            eq(jobId), eq("retry-key"), any(nl.saxion.e6.recondition.domain.workflow.StepSubmission.class)))
        .thenThrow(new BadRequestException("Invalid argument"));

    try (Response response = jobsResource.submitStepAction(jobId, "retry-key", submission)) {
      assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
      assertEquals("Invalid argument", response.getEntity());
    }
  }

  @Test
  void testSubmitStepAction_Conflict() throws Exception {
    String jobId = "job-123";
    StepSubmission submission = new StepSubmission("step-1", 1L);
    when(jobService.submitStepAction(
            eq(jobId), eq("retry-key"), any(nl.saxion.e6.recondition.domain.workflow.StepSubmission.class)))
        .thenThrow(new ClientErrorException("Stale action revision", 409))
        .thenThrow(new ClientErrorException("Job is locked", 409))
        .thenThrow(new ClientErrorException("Idempotency key already used", 409));

    for (String message : List.of("Stale action revision", "Job is locked", "Idempotency key already used")) {
      try (Response response = jobsResource.submitStepAction(jobId, "retry-key", submission)) {
        assertEquals(Response.Status.CONFLICT.getStatusCode(), response.getStatus());
        assertEquals(message, response.getEntity());
      }
    }
  }

  @Test
  void testSubmitStepAction_ServerError() throws Exception {
    String jobId = "job-123";
    StepSubmission submission = new StepSubmission("step-1", 1L);
    when(jobService.submitStepAction(
            eq(jobId), eq("retry-key"), any(nl.saxion.e6.recondition.domain.workflow.StepSubmission.class)))
        .thenThrow(new RuntimeException("Server error"));

    assertThrows(
        ServerErrorException.class, () -> jobsResource.submitStepAction(jobId, "retry-key", submission));
  }

  @Test
  void testGetCurrentAction_Success() {
    String jobId = "job-123";
    nl.saxion.e6.recondition.domain.workflow.StepAction domainAction =
        new nl.saxion.e6.recondition.domain.workflow.StepAction(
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

    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> jobsResource.getCurrentAction(jobId));
  }

  @Test
  void testGetJobStatus_Success() {
    String jobId = "job-123";
    JobStatusInfo info =
        new JobStatusInfo(
            jobId, JobStatus.IN_PROGRESS, "safety-gate", 3, null, "safety", "Safety");

    when(jobService.getJobStatusInfo(jobId)).thenReturn(info);

    Response response = jobsResource.getJobStatus(jobId);

    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    var body = (nl.saxion.e6.recondition.api.v1.model.JobStatusInfo) response.getEntity();
    assertNotNull(body);
    assertEquals(jobId, body.getJobId());
    assertEquals(nl.saxion.e6.recondition.api.v1.model.JobStatus.IN_PROGRESS, body.getStatus());
    assertEquals("safety-gate", body.getCurrentStepKey());
    assertEquals("safety", body.getCurrentSectionKey());
    assertEquals("Safety", body.getCurrentSection());
    assertEquals(3, body.getTotalStepsCompleted());
    assertNull(body.getFinalGrade());
  }

  @Test
  void testGetJobStatus_Completed() {
    when(jobService.getJobStatusInfo("job-123")).thenReturn(
        new JobStatusInfo(
            "job-123", JobStatus.COMPLETED, null, 5, "A"));

    try (Response response = jobsResource.getJobStatus("job-123")) {
      var body = (nl.saxion.e6.recondition.api.v1.model.JobStatusInfo) response.getEntity();
      assertEquals(nl.saxion.e6.recondition.api.v1.model.JobStatus.COMPLETED, body.getStatus());
      assertNull(body.getCurrentStepKey());
      assertEquals(5, body.getTotalStepsCompleted());
      assertEquals("A", body.getFinalGrade());
    }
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
  void testResolveEscalation_Success() throws Exception {
    String jobId = "job-123";
    EscalationResolution resolution =
        new EscalationResolution(
            EscalationDecision.UNLOCK_AND_PROCEED, "Secondary safety check passed");
    resolution.setSupervisorId(99L);

    nl.saxion.e6.recondition.domain.workflow.EscalationResolution domainResolution =
        new nl.saxion.e6.recondition.domain.workflow.EscalationResolution(
            99L,
            "UNLOCK_AND_PROCEED",
            "Secondary safety check passed");

    nl.saxion.e6.recondition.domain.workflow.StepAction updatedDomainAction =
        new nl.saxion.e6.recondition.domain.workflow.StepAction(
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
  void testResolveEscalation_ServerError() throws Exception {
    String jobId = "job-123";
    EscalationResolution resolution =
        new EscalationResolution(
            EscalationDecision.UNLOCK_AND_PROCEED, "Secondary safety check passed");
    nl.saxion.e6.recondition.domain.workflow.EscalationResolution domainResolution =
        new nl.saxion.e6.recondition.domain.workflow.EscalationResolution(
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
    assertEquals(nl.saxion.e6.recondition.domain.JobExecutionState.ALL, filter.getValue().getExecutionState());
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
        List.of(nl.saxion.e6.recondition.api.v1.model.JobStatus.ON_HOLD,
            nl.saxion.e6.recondition.api.v1.model.JobStatus.IN_PROGRESS),
        JobExecutionState.CLOSED, 1L, 2L, 0, 10)) {
      assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
      Page body = (Page) response.getEntity();
      assertEquals(1, body.getTotalCount());
      assertEquals(1, body.getData().size());
    }
    ArgumentCaptor<JobFilter> filter = ArgumentCaptor.forClass(JobFilter.class);
    verify(jobService).listJobs(filter.capture(), any(Cursor.class));
    assertEquals(nl.saxion.e6.recondition.domain.JobExecutionState.CLOSED, filter.getValue().getExecutionState());
    assertEquals(List.of(JobStatus.ON_HOLD, JobStatus.IN_PROGRESS), filter.getValue().getStatus());
    assertEquals(1L, filter.getValue().getOperatorId());
    assertEquals(2L, filter.getValue().getOrganizationId());
  }

  @Test
  void testQueueExecutionStatesAndDefaults() {
    var jobs = new PagedResult<JobSummary>(List.of(), 10, 0, 0L);
    var escalations = new PagedResult<EscalationSummary>(List.of(), 10, 0, 0L);
    when(jobService.listJobs(any(JobFilter.class), any(Cursor.class))).thenReturn(jobs);
    when(jobService.listEscalations(any(JobFilter.class), any(Cursor.class))).thenReturn(escalations);

    for (JobExecutionState state : new JobExecutionState[] {null, JobExecutionState.OPEN, JobExecutionState.CLOSED, JobExecutionState.ALL}) {
      try (Response ignored = jobsResource.listJobs(null, state, null, null, null, null);
           Response ignoredEscalation = jobsResource.listEscalations(state, null, null, null, null)) {
        assertEquals(Response.Status.OK.getStatusCode(), ignored.getStatus());
        assertEquals(Response.Status.OK.getStatusCode(), ignoredEscalation.getStatus());
      }
    }

    ArgumentCaptor<JobFilter> jobFilters = ArgumentCaptor.forClass(JobFilter.class);
    ArgumentCaptor<JobFilter> escalationFilters = ArgumentCaptor.forClass(JobFilter.class);
    verify(jobService, org.mockito.Mockito.times(4)).listJobs(jobFilters.capture(), any(Cursor.class));
    verify(jobService, org.mockito.Mockito.times(4)).listEscalations(escalationFilters.capture(), any(Cursor.class));
    assertEquals(List.of(nl.saxion.e6.recondition.domain.JobExecutionState.ALL,
        nl.saxion.e6.recondition.domain.JobExecutionState.OPEN,
        nl.saxion.e6.recondition.domain.JobExecutionState.CLOSED,
        nl.saxion.e6.recondition.domain.JobExecutionState.ALL),
        jobFilters.getAllValues().stream().map(JobFilter::getExecutionState).toList());
    assertEquals(List.of(nl.saxion.e6.recondition.domain.JobExecutionState.OPEN,
        nl.saxion.e6.recondition.domain.JobExecutionState.OPEN,
        nl.saxion.e6.recondition.domain.JobExecutionState.CLOSED,
        nl.saxion.e6.recondition.domain.JobExecutionState.ALL),
        escalationFilters.getAllValues().stream().map(JobFilter::getExecutionState).toList());
  }

  @Test
  void testListJobs_ServerError() {
    when(jobService.listJobs(any(JobFilter.class), any(Cursor.class)))
        .thenThrow(new RuntimeException("Error"));

    assertThrows(
        ServerErrorException.class, () -> jobsResource.listJobs(null, null, null, null, 0, 10));
  }
}
