package nl.saxion.e6.recondition.resource.v1;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowException;
import io.temporal.client.WorkflowOptions;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.api.v1.JobsApi;
import nl.saxion.e6.recondition.api.v1.model.EscalationResolution;
import nl.saxion.e6.recondition.api.v1.model.JobStatusInfo;
import nl.saxion.e6.recondition.api.v1.model.StartJobRequest;
import nl.saxion.e6.recondition.api.v1.model.StepAction;
import nl.saxion.e6.recondition.api.v1.model.StepRulePrompt;
import nl.saxion.e6.recondition.api.v1.model.StepSubmission;
import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflow;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflowInput;
import org.slf4j.Logger;

/**
 * Jakarta REST Resource implementing JobsApi to manage reconditioning job lifecycles.
 */
@RequestScoped
public class JobsResource implements JobsApi {

  public static final String TASK_QUEUE = "reconditioner-task-queue";

  @Inject private WorkflowClient workflowClient;
  @Inject private DeviceTypeDao deviceTypeDao;
  @Inject private SecurityIdentity securityIdentity;
  @Inject private Logger logger;

  @Override
  public Response startJob(StartJobRequest startJobRequest) {
    if (startJobRequest == null
        || startJobRequest.getDeviceTypeId() == null
        || startJobRequest.getDeviceIdentifier() == null
        || startJobRequest.getDeviceIdentifier().isBlank()) {
      return Response.status(Status.BAD_REQUEST).build();
    }

    logger.debug("Starting reconditioning job for deviceTypeId: {}", startJobRequest.getDeviceTypeId());

    try {
      DeviceType deviceType =
          deviceTypeDao
              .find(startJobRequest.getDeviceTypeId())
              .orElseThrow(
                  () ->
                      new NotFoundException(
                          "Device type not found: " + startJobRequest.getDeviceTypeId()));

      var user = securityIdentity != null ? securityIdentity.getRealUser() : null;
      Long operatorId = user != null ? user.getId() : 1L;
      Long organizationId =
          (user != null && user.getOrganization() != null) ? user.getOrganization().getId() : null;

      String jobId = "job-" + UUID.randomUUID();

      ReconditionerWorkflowInput workflowInput =
          new ReconditionerWorkflowInput(
              jobId,
              startJobRequest.getDeviceTypeId(),
              startJobRequest.getDeviceIdentifier(),
              operatorId,
              organizationId);

      WorkflowOptions options =
          WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).setWorkflowId(jobId).build();

      ReconditionerWorkflow workflowStub =
          workflowClient.newWorkflowStub(ReconditionerWorkflow.class, options);

      // Start workflow asynchronously
      WorkflowClient.start(workflowStub::run, workflowInput);

      // Query initial action to return to frontend
      nl.saxion.e6.reconditioner.workflow.StepAction initialAction =
          workflowStub.getCurrentAction();

      return Response.status(Status.CREATED).entity(mapToApi(initialAction)).build();
    } catch (NotFoundException e) {
      logger.warn("Device type not found: {}", e.getMessage());
      return Response.status(Status.NOT_FOUND).build();
    } catch (Exception e) {
      logger.error("Error starting reconditioning job", e);
      return Response.status(Status.INTERNAL_SERVER_ERROR).build();
    }
  }

  @Override
  public Response submitStepAction(
      String jobId, String idempotencyKey, StepSubmission stepSubmission) {
    if (jobId == null || stepSubmission == null || stepSubmission.getStepKey() == null) {
      return Response.status(Status.BAD_REQUEST).build();
    }

    logger.debug("Submitting step action for jobId: {}, stepKey: {}", jobId, stepSubmission.getStepKey());

    try {
      ReconditionerWorkflow workflowStub =
          workflowClient.newWorkflowStub(ReconditionerWorkflow.class, jobId);

      nl.saxion.e6.reconditioner.workflow.StepSubmission domainSubmission =
          new nl.saxion.e6.reconditioner.workflow.StepSubmission(
              stepSubmission.getStepKey(),
              stepSubmission.getOperatorId(),
              stepSubmission.getAnswers(),
              stepSubmission.getAssetReferences(),
              stepSubmission.getOperatorNotes());

      nl.saxion.e6.reconditioner.workflow.StepAction nextAction =
          workflowStub.submitStepAction(domainSubmission);

      return Response.ok(mapToApi(nextAction)).build();
    } catch (IllegalArgumentException | IllegalStateException e) {
      logger.warn("Validation error submitting step for job {}: {}", jobId, e.getMessage());
      return Response.status(Status.BAD_REQUEST).entity(e.getMessage()).build();
    } catch (WorkflowException e) {
      logger.error("Temporal error submitting step for job {}: {}", jobId, e.getMessage());
      return Response.status(Status.NOT_FOUND).build();
    } catch (Exception e) {
      logger.error("Unexpected error submitting step for job {}", jobId, e);
      return Response.status(Status.INTERNAL_SERVER_ERROR).build();
    }
  }

  @Override
  public Response getCurrentAction(String jobId) {
    if (jobId == null || jobId.isBlank()) {
      return Response.status(Status.BAD_REQUEST).build();
    }

    try {
      ReconditionerWorkflow workflowStub =
          workflowClient.newWorkflowStub(ReconditionerWorkflow.class, jobId);

      nl.saxion.e6.reconditioner.workflow.StepAction action = workflowStub.getCurrentAction();
      if (action == null) {
        return Response.status(Status.NOT_FOUND).build();
      }

      return Response.ok(mapToApi(action)).build();
    } catch (Exception e) {
      logger.warn("Error getting current action for job {}: {}", jobId, e.getMessage());
      return Response.status(Status.NOT_FOUND).build();
    }
  }

  @Override
  public Response getJobStatus(String jobId) {
    if (jobId == null || jobId.isBlank()) {
      return Response.status(Status.BAD_REQUEST).build();
    }

    try {
      ReconditionerWorkflow workflowStub =
          workflowClient.newWorkflowStub(ReconditionerWorkflow.class, jobId);

      nl.saxion.e6.reconditioner.workflow.JobStatus status = workflowStub.getJobStatus();
      nl.saxion.e6.reconditioner.workflow.StepAction currentAction =
          workflowStub.getCurrentAction();

      JobStatusInfo info = new JobStatusInfo(jobId, mapStatus(status));
      if (currentAction != null) {
        info.setCurrentStepKey(currentAction.stepKey());
      }

      return Response.ok(info).build();
    } catch (Exception e) {
      logger.warn("Error getting status for job {}: {}", jobId, e.getMessage());
      return Response.status(Status.NOT_FOUND).build();
    }
  }

  @Override
  public Response resolveEscalation(
      String jobId, EscalationResolution escalationResolution) {
    if (jobId == null || escalationResolution == null || escalationResolution.getDecision() == null) {
      return Response.status(Status.BAD_REQUEST).build();
    }

    logger.debug("Resolving escalation for jobId: {}, decision: {}", jobId, escalationResolution.getDecision());

    try {
      ReconditionerWorkflow workflowStub =
          workflowClient.newWorkflowStub(ReconditionerWorkflow.class, jobId);

      nl.saxion.e6.reconditioner.workflow.EscalationResolution domainResolution =
          new nl.saxion.e6.reconditioner.workflow.EscalationResolution(
              escalationResolution.getSupervisorId(),
              escalationResolution.getDecision().name(),
              escalationResolution.getJustificationText());

      workflowStub.resolveEscalation(domainResolution);

      nl.saxion.e6.reconditioner.workflow.StepAction updatedAction =
          workflowStub.getCurrentAction();

      return Response.ok(mapToApi(updatedAction)).build();
    } catch (Exception e) {
      logger.error("Error resolving escalation for job {}", jobId, e);
      return Response.status(Status.NOT_FOUND).build();
    }
  }

  // --- Mapping Helpers ---

  private StepAction mapToApi(nl.saxion.e6.reconditioner.workflow.StepAction domain) {
    if (domain == null) {
      return null;
    }

    StepAction api = new StepAction(domain.jobId(), domain.stepKey(), mapStatus(domain.status()));
    api.setDisplayName(domain.displayName());
    api.setInstructionText(domain.instructionText());
    api.setStepType(domain.stepType());
    api.setRequired(domain.required());
    api.setPhotoRequired(domain.photoRequired());
    api.setCompletionMessage(domain.completionMessage());

    if (domain.rules() != null) {
      List<StepRulePrompt> rulePrompts = new ArrayList<>();
      for (nl.saxion.e6.reconditioner.workflow.StepRulePrompt r : domain.rules()) {
        StepRulePrompt p = new StepRulePrompt(r.ruleKey(), r.promptText());
        p.setRuleType(r.ruleType());
        p.setDescription(r.description());
        p.setMetadata(r.metadata());
        rulePrompts.add(p);
      }
      api.setRules(rulePrompts);
    }

    return api;
  }

  private nl.saxion.e6.recondition.api.v1.model.JobStatus mapStatus(
      nl.saxion.e6.reconditioner.workflow.JobStatus status) {
    if (status == null) {
      return nl.saxion.e6.recondition.api.v1.model.JobStatus.IN_PROGRESS;
    }
    return switch (status) {
      case INITIALIZING -> nl.saxion.e6.recondition.api.v1.model.JobStatus.INITIALIZING;
      case IN_PROGRESS -> nl.saxion.e6.recondition.api.v1.model.JobStatus.IN_PROGRESS;
      case AWAITING_SUPERVISOR -> nl.saxion.e6.recondition.api.v1.model.JobStatus.AWAITING_SUPERVISOR;
      case COMPLETED -> nl.saxion.e6.recondition.api.v1.model.JobStatus.COMPLETED;
      case FAILED -> nl.saxion.e6.recondition.api.v1.model.JobStatus.FAILED;
      case SCRAPPED -> nl.saxion.e6.recondition.api.v1.model.JobStatus.SCRAPPED;
    };
  }
}
