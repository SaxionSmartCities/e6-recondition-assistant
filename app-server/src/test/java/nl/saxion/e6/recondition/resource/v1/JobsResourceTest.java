package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import jakarta.ws.rs.core.Response;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import nl.saxion.e6.recondition.api.v1.model.EscalationResolution;
import nl.saxion.e6.recondition.api.v1.model.JobStatusInfo;
import nl.saxion.e6.recondition.api.v1.model.StartJobRequest;
import nl.saxion.e6.recondition.api.v1.model.StepAction;
import nl.saxion.e6.recondition.api.v1.model.StepSubmission;
import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.reconditioner.workflow.JobStatus;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;

@ExtendWith(MockitoExtension.class)
class JobsResourceTest {

  @Mock private WorkflowClient workflowClient;
  @Mock private DeviceTypeDao deviceTypeDao;
  @Mock private SecurityIdentity securityIdentity;
  @Mock private Logger logger;
  @Mock private ReconditionerWorkflow workflowStub;

  @InjectMocks private JobsResource jobsResource;

  private DeviceType deviceType;
  private User user;

  @BeforeEach
  void setUp() {
    deviceType = new DeviceType();
    deviceType.setId(1L);

    user = new User();
    user.setId(42L);
    Organization org = new Organization();
    org.setId(10L);
    user.setOrganization(org);
  }

  @Test
  void testStartJob_Success() {
    StartJobRequest request = new StartJobRequest(1L, "SN-TEST-1234");

    when(deviceTypeDao.find(1L)).thenReturn(Optional.of(deviceType));
    when(securityIdentity.getRealUser()).thenReturn(user);
    when(workflowClient.newWorkflowStub(eq(ReconditionerWorkflow.class), any(WorkflowOptions.class)))
        .thenReturn(workflowStub);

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
    when(workflowStub.getCurrentAction()).thenReturn(domainAction);

    Response response = jobsResource.startJob(request);

    assertEquals(Response.Status.CREATED.getStatusCode(), response.getStatus());
    assertNotNull(response.getEntity());
    StepAction action = (StepAction) response.getEntity();
    assertEquals("initial-evidence", action.getStepKey());
    assertEquals("Intake Evidence", action.getDisplayName());
  }

  @Test
  void testStartJob_DeviceTypeNotFound() {
    StartJobRequest request = new StartJobRequest(999L, "SN-UNKNOWN");
    when(deviceTypeDao.find(999L)).thenReturn(Optional.empty());

    Response response = jobsResource.startJob(request);

    assertEquals(Response.Status.NOT_FOUND.getStatusCode(), response.getStatus());
  }

  @Test
  void testStartJob_BadRequest() {
    Response response1 = jobsResource.startJob(null);
    assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response1.getStatus());

    Response response2 = jobsResource.startJob(new StartJobRequest(null, "SN-123"));
    assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response2.getStatus());

    Response response3 = jobsResource.startJob(new StartJobRequest(1L, ""));
    assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response3.getStatus());
  }

  @Test
  void testSubmitStepAction_Success() {
    String jobId = "job-123";
    StepSubmission submission = new StepSubmission("initial-evidence");
    submission.setOperatorId(42L);
    submission.setAssetReferences(List.of("http://storage/photo.jpg"));

    when(workflowClient.newWorkflowStub(eq(ReconditionerWorkflow.class), eq(jobId)))
        .thenReturn(workflowStub);

    nl.saxion.e6.reconditioner.workflow.StepAction nextAction =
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
    when(workflowStub.submitStepAction(any(nl.saxion.e6.reconditioner.workflow.StepSubmission.class)))
        .thenReturn(nextAction);

    Response response = jobsResource.submitStepAction(jobId, null, submission);

    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    StepAction action = (StepAction) response.getEntity();
    assertEquals("safety-gate", action.getStepKey());
  }

  @Test
  void testSubmitStepAction_BadRequest() {
    Response response1 = jobsResource.submitStepAction(null, null, new StepSubmission("step-1"));
    assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response1.getStatus());

    Response response2 = jobsResource.submitStepAction("job-1", null, null);
    assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response2.getStatus());
  }

  @Test
  void testGetCurrentAction_Success() {
    String jobId = "job-123";
    when(workflowClient.newWorkflowStub(eq(ReconditionerWorkflow.class), eq(jobId)))
        .thenReturn(workflowStub);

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
    when(workflowStub.getCurrentAction()).thenReturn(domainAction);

    Response response = jobsResource.getCurrentAction(jobId);

    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    StepAction action = (StepAction) response.getEntity();
    assertEquals("visual-inspection", action.getStepKey());
  }

  @Test
  void testGetJobStatus_Success() {
    String jobId = "job-123";
    when(workflowClient.newWorkflowStub(eq(ReconditionerWorkflow.class), eq(jobId)))
        .thenReturn(workflowStub);

    when(workflowStub.getJobStatus()).thenReturn(JobStatus.IN_PROGRESS);
    when(workflowStub.getCurrentAction())
        .thenReturn(
            new nl.saxion.e6.reconditioner.workflow.StepAction(
                jobId, "safety-gate", "Safety", "Check", "GATE", true, false, List.of(), JobStatus.IN_PROGRESS, null));

    Response response = jobsResource.getJobStatus(jobId);

    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    JobStatusInfo info = (JobStatusInfo) response.getEntity();
    assertEquals(jobId, info.getJobId());
    assertEquals("safety-gate", info.getCurrentStepKey());
  }

  @Test
  void testResolveEscalation_Success() {
    String jobId = "job-123";
    EscalationResolution resolution =
        new EscalationResolution(
            EscalationResolution.DecisionEnum.UNLOCK_AND_PROCEED, "Secondary safety check passed");
    resolution.setSupervisorId(99L);

    when(workflowClient.newWorkflowStub(eq(ReconditionerWorkflow.class), eq(jobId)))
        .thenReturn(workflowStub);

    nl.saxion.e6.reconditioner.workflow.StepAction updatedAction =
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
    when(workflowStub.getCurrentAction()).thenReturn(updatedAction);

    Response response = jobsResource.resolveEscalation(jobId, resolution);

    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    verify(workflowStub).resolveEscalation(any(nl.saxion.e6.reconditioner.workflow.EscalationResolution.class));
  }

  @Test
  void testResolveEscalation_BadRequest() {
    Response response = jobsResource.resolveEscalation(null, null);
    assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
  }
}
