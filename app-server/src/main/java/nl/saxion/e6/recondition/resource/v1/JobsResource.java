package nl.saxion.e6.recondition.resource.v1;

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
import nl.saxion.e6.recondition.mapping.PageMapper;
import nl.saxion.e6.recondition.mapping.StepActionMapper;
import nl.saxion.e6.recondition.service.JobService;
import nl.saxion.e6.recondition.service.JobStartupException;
import nl.saxion.e6.recondition.utils.Cursor;
import org.slf4j.Logger;

import java.util.List;

/**
 * Jakarta REST Resource implementing JobsApi to manage reconditioning job lifecycles.
 */
@RequestScoped
@RolesAllowed({"operator", "technician", "supervisor", "administrator"})
public class JobsResource implements JobsApi {

    public static final String TASK_QUEUE = "reconditioner-task-queue";

    @Inject
    private Logger logger;
    @Inject
    private JobService jobService;
    @Inject
    StepActionMapper stepActionMapper;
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
            var stepAction = jobService.startJob(startJobRequest.getDeviceTypeId(), startJobRequest.getDeviceIdentifier(), startJobRequest.getOrganizationId());

            return Response.status(Status.CREATED).entity(stepActionMapper.map(stepAction)).build();
        } catch (JobStartupException e) {
            int status = e.isUncertain() ? 504 :
                    ("MissingConfiguration".equals(e.getCode()) ? 404 :
                            ("InvalidConfiguration".equals(e.getCode()) ? 422 : 500));
            return Response.status(status).entity(java.util.Map.of(
                    "jobId", e.getJobId(), "code", e.getCode(), "message", e.getMessage())).build();
        } catch (nl.saxion.e6.recondition.exceptions.NotFoundException e) {
            return Response.status(Status.NOT_FOUND).entity(e.getMessage()).build();
        } catch (BusinessException e) {
            throw new WebApplicationException(e);
        } catch (WebApplicationException e) {
            throw e;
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
        } catch (WebApplicationException e) {
            throw e;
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
            var result = new nl.saxion.e6.recondition.api.v1.model.JobStatusInfo();
            result.setJobId(info.jobId());
            result.setStatus(JobStatus.valueOf(info.status().name()));
            result.setCurrentStepKey(info.currentStepKey());
            result.setTotalStepsCompleted(info.totalStepsCompleted());
            result.setFinalGrade(info.finalGrade());
            return Response.ok(result).build();
        } catch (WebApplicationException e) {
            throw e;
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
        } catch (WebApplicationException e) {
            throw e;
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
        } catch (WebApplicationException e) {
            throw e;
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
        } catch (WebApplicationException e) {
            throw e;
        } catch (Exception e) {
            throw new ServerErrorException("Error resolving escalation for job {}" + jobId, Status.INTERNAL_SERVER_ERROR, e);
        }
    }

}
