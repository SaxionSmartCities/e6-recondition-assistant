package nl.saxion.e6.recondition.resource.v1;

import io.temporal.client.WorkflowClient;
import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.ServerErrorException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import nl.saxion.e6.recondition.api.v1.JobsApi;
import nl.saxion.e6.recondition.api.v1.model.EscalationResolution;
import nl.saxion.e6.recondition.api.v1.model.JobExecutionState;
import nl.saxion.e6.recondition.api.v1.model.JobExecutionStatus;
import nl.saxion.e6.recondition.api.v1.model.JobStatus;
import nl.saxion.e6.recondition.api.v1.model.StartJobRequest;
import nl.saxion.e6.recondition.api.v1.model.StepSubmission;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.mapping.EscalationResolutionMapper;
import nl.saxion.e6.recondition.mapping.EscalationSummaryMapper;
import nl.saxion.e6.recondition.mapping.JobSummaryMapper;
import nl.saxion.e6.recondition.mapping.PageMapper;
import nl.saxion.e6.recondition.mapping.StepActionMapper;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.JobService;
import nl.saxion.e6.recondition.utils.Cursor;
import org.slf4j.Logger;

import java.util.List;

/**
 * Jakarta REST Resource implementing JobsApi to manage reconditioning job lifecycles.
 */
@RequestScoped
@RolesAllowed({"operator", "technician", "supervisor"})
public class JobsResource implements JobsApi {

    public static final String TASK_QUEUE = "reconditioner-task-queue";

    @Inject
    private WorkflowClient workflowClient;
    // FIXME This is not allowed
    @Inject
    private DeviceTypeDao deviceTypeDao;
    @Inject
    private SecurityIdentity securityIdentity;
    @Inject
    private Logger logger;
    @Inject
    private JobService jobService;
    @Inject
    StepActionMapper stepActionMapper;
    @Inject
    JobSummaryMapper jobSummaryMapper;
    @Inject
    EscalationSummaryMapper escalationSummaryMapper;
    @Inject
    PageMapper pageMapper;
    @Inject
    EscalationResolutionMapper escalationResolutionMapper;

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
            var stepAction = jobService.startJob(startJobRequest.getDeviceTypeId(), startJobRequest.getDeviceIdentifier());

            return Response.status(Status.CREATED).entity(stepActionMapper.map(stepAction)).build();
        } catch (BusinessException e) {
            throw new WebApplicationException(e);
        } catch (Exception e) {
            throw new ServerErrorException(Status.INTERNAL_SERVER_ERROR, e);
        }
    }

    @Override
    public Response submitStepAction(
            String jobId, String idempotencyKey, StepSubmission stepSubmission) {
        if (jobId == null || jobId.isBlank() || idempotencyKey == null || idempotencyKey.isBlank()
                || stepSubmission == null || stepSubmission.getStepKey() == null
                || stepSubmission.getStepKey().isBlank() || stepSubmission.getActionRevision() == null) {
            return Response.status(Status.BAD_REQUEST)
                    .entity("jobId, idempotencyKey, stepKey and actionRevision are required").build();
        }
        try {
            // map api to domain StepAction
            nl.saxion.e6.reconditioner.workflow.StepSubmission domainSubmission =
                    new nl.saxion.e6.reconditioner.workflow.StepSubmission(
                            stepSubmission.getStepKey(),
                            stepSubmission.getOperatorId(),
                            stepSubmission.getAnswers(),
                            stepSubmission.getAssetReferences(),
                            stepSubmission.getOperatorNotes(),
                            stepSubmission.getActionRevision());
            var nextAction = jobService.submitStepAction(jobId, idempotencyKey, domainSubmission);
            return Response.ok(stepActionMapper.map(nextAction)).build();
        } catch (jakarta.ws.rs.ClientErrorException e) {
            return Response.status(e.getResponse().getStatus()).entity(e.getMessage()).build();
        } catch (io.temporal.client.WorkflowNotFoundException e) {
            return Response.status(Status.NOT_FOUND).entity("Job not found or no longer running").build();
        } catch (Exception e) {
            throw new ServerErrorException(Status.INTERNAL_SERVER_ERROR, e);
        }
    }

    @Override
    public Response getCurrentAction(String jobId) {
        if (jobId == null || jobId.isBlank()) {
            return Response.status(Status.BAD_REQUEST).build();
        }

        try {
            var action = jobService.getCurrentStepAction(jobId);
            if (action == null) {
                throw new NotFoundException("No such active job:" + jobId);
            }
            return Response.ok(stepActionMapper.map(action)).build();
        } catch (Exception e) {
            throw new ServerErrorException(Status.INTERNAL_SERVER_ERROR, e);
        }
    }

    @Override
    public Response getJobStatus(String jobId) {
        if (jobId == null || jobId.isBlank()) {
            return Response.status(Status.BAD_REQUEST).build();
        }

        try {
            var info = jobService.getJobStatusInfo(jobId);
            // Fixme add a mapper
            return Response.ok().build();
        } catch (Exception e) {
            throw new ServerErrorException(Status.INTERNAL_SERVER_ERROR, e);
        }
    }

    @Override
    public Response listJobs(List<JobExecutionStatus> executionStatus, List<JobStatus> status,
                             JobExecutionState executionState, Long assignedOperator, Long organizationId,
                             Integer offset, Integer size) {
        int pageIndex = (offset != null && offset >= 0) ? offset : 0;
        int pageSize = (size != null && size > 0) ? size : 100;

        try {
            var cursor = new Cursor(pageSize, pageIndex);
            var filter = new JobFilter();
            filter.setExecutionStatus(executionStatus == null ? null : executionStatus.stream()
                    .map(value -> nl.saxion.e6.recondition.domain.JobExecutionStatus.valueOf(value.name())).toList());
            filter.setStatus(status == null ? null : status.stream()
                    .map(value -> nl.saxion.e6.reconditioner.workflow.JobStatus.valueOf(value.name())).toList());
            if (executionState != null && executionState != JobExecutionState.ALL) {
                if (executionState == JobExecutionState.OPEN) {
                    filter.setExecutionStatus(nl.saxion.e6.recondition.domain.JobExecutionStatus.getOpenStates());
                } else {
                    filter.setExecutionStatus(nl.saxion.e6.recondition.domain.JobExecutionStatus.getClosedStates());
                }
            }
            filter.setOperatorId(assignedOperator);
            filter.setOrganizationId(organizationId);
            var result = jobService.listJobs(filter, cursor);
            return Response.ok(pageMapper.mapJobSummaryPage(result)).build();
        } catch (Exception e) {
            throw new ServerErrorException("Error retrieving job list", Status.INTERNAL_SERVER_ERROR, e);
        }
    }

    @Override
    public Response listEscalations(JobExecutionState executionState, Long assignedOperator, Long organizationId, Integer offset, Integer size) {
        int pageIndex = (offset != null && offset >= 0) ? offset : 0;
        int pageSize = (size != null && size > 0) ? size : 10;
        try {
            var cursor = new Cursor(pageSize, pageIndex);
            var filter = new JobFilter();
            if (executionState == null || executionState == JobExecutionState.OPEN) {
                filter.setExecutionStatus(nl.saxion.e6.recondition.domain.JobExecutionStatus.getOpenStates());
            } else if (executionState == JobExecutionState.CLOSED) {
                filter.setExecutionStatus(nl.saxion.e6.recondition.domain.JobExecutionStatus.getClosedStates());
            }
            filter.setOperatorId(assignedOperator);
            filter.setOrganizationId(organizationId);
            var results = jobService.listEscalations(filter, cursor);
            return Response.ok(pageMapper.mapEscalationSummaryPage(results)).build();
        } catch (Exception e) {
            throw new ServerErrorException("Error retrieving job list", Status.INTERNAL_SERVER_ERROR, e);
        }
    }

    @Override
    public Response resolveEscalation(String jobId, EscalationResolution escalationResolution) {
        if (jobId == null || escalationResolution == null || escalationResolution.getDecision() == null) {
            return Response.status(Status.BAD_REQUEST).build();
        }

        try {
            var nextAction = jobService.resolveEscalation(jobId, escalationResolutionMapper.map(escalationResolution));
            return Response.ok(stepActionMapper.map(nextAction)).build();
        } catch (Exception e) {
            throw new ServerErrorException("Error resolving escalation for job {}" + jobId, Status.INTERNAL_SERVER_ERROR, e);
        }
    }

    // --- Mapping Helpers ---

//  private StepAction mapToApi(nl.saxion.e6.reconditioner.workflow.StepAction domain) {
//    if (domain == null) {
//      return null;
//    }
//
//    StepAction api = new StepAction(domain.jobId(), domain.stepKey(), mapStatus(domain.status()));
//    api.setDisplayName(domain.displayName());
//    api.setInstructionText(domain.instructionText());
//    api.setStepType(domain.stepType());
//    api.setRequired(domain.required());
//    api.setPhotoRequired(domain.photoRequired());
//    api.setCompletionMessage(domain.completionMessage());
//
//    if (domain.rules() != null) {
//      List<StepRulePrompt> rulePrompts = new ArrayList<>();
//      for (nl.saxion.e6.reconditioner.workflow.StepRulePrompt r : domain.rules()) {
//        StepRulePrompt p = new StepRulePrompt(r.ruleKey(), r.promptText());
//        p.setRuleType(r.ruleType());
//        p.setDescription(r.description());
//        p.setMetadata(r.metadata());
//        rulePrompts.add(p);
//      }
//      api.setRules(rulePrompts);
//    }
//
//    return api;
//  }
//
//  private nl.saxion.e6.recondition.api.v1.model.JobStatus mapStatus(
//      nl.saxion.e6.reconditioner.workflow.JobStatus status) {
//    if (status == null) {
//      return nl.saxion.e6.recondition.api.v1.model.JobStatus.IN_PROGRESS;
//    }
//    return switch (status) {
//      case INITIALIZING -> JobStatus.INITIALIZING;
//        case INTAKE -> JobStatus.INTAKE;
//        case IN_PROGRESS -> JobStatus.IN_PROGRESS;
//      case AWAITING_SUPERVISOR -> JobStatus.AWAITING_SUPERVISOR;
//        case SAFETY_GATE -> JobStatus.SAFETY_GATE;
//        case ESCALATED -> JobStatus.ESCALATED;
//        case TECH_REVIEW -> JobStatus.TECH_REVIEW;
//        case COMPLETED -> JobStatus.COMPLETED;
//      case FAILED -> JobStatus.FAILED;
//      case SCRAPPED -> JobStatus.SCRAPPED;
//    };
//  }
}
