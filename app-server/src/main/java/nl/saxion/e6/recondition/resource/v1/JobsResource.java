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
    public Response changeJobHold(String jobId, String idempotencyKey,
                                  nl.saxion.e6.recondition.api.v1.model.JobHoldCommand command) {
        if (command == null || command.getOperation() == null || command.getActionRevision() == null)
            throw new jakarta.ws.rs.BadRequestException("Operation and action revision required");
        var action = jobService.changeHold(jobId, idempotencyKey, command.getActionRevision(),
                command.getReason(), command.getOperation() == nl.saxion.e6.recondition.api.v1.model.JobHoldCommand.OperationEnum.RESUME);
        return Response.ok(stepActionMapper.map(action)).build();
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
            nl.saxion.e6.recondition.domain.workflow.StepSubmission domainSubmission =
                    new nl.saxion.e6.recondition.domain.workflow.StepSubmission(
                            stepSubmission.getStepKey(),
                            stepSubmission.getOperatorId(),
                            stepSubmission.getAnswers(),
                            stepSubmission.getAssetReferences(),
                            stepSubmission.getOperatorNotes(),
                            stepSubmission.getActionRevision(),
                            stepSubmission.getHazardReported(),
                            stepSubmission.getUnacceptableResponse() == null ? null : stepSubmission.getUnacceptableResponse().name());
            var nextAction = jobService.submitStepAction(jobId, idempotencyKey, domainSubmission);
            return Response.ok(stepActionMapper.map(nextAction)).build();
        } catch (nl.saxion.e6.recondition.exceptions.NotFoundException e) {
            return Response.status(Status.NOT_FOUND).entity(e.getMessage()).build();
        } catch (WebApplicationException e) {
            return Response.status(e.getResponse().getStatus()).entity(e.getMessage()).build();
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
            result.setCurrentSectionKey(info.currentSectionKey());
            result.setCurrentSection(info.currentSection());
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
    public Response listJobs(List<JobStatus> status,
                             JobExecutionState executionState, Long assignedOperator, Long organizationId,
                             Integer offset, Integer size) {
        int pageIndex = (offset != null && offset >= 0) ? offset : 0;
        int pageSize = (size != null && size > 0) ? size : 100;

        try {
            var cursor = new Cursor(pageSize, pageIndex);
            var filter = new JobFilter();
            filter.setStatus(status == null ? null : status.stream()
                    .map(value -> nl.saxion.e6.recondition.domain.JobStatus.valueOf(value.name())).toList());
            filter.setExecutionState(nl.saxion.e6.recondition.domain.JobExecutionState.valueOf(
                    (executionState == null ? JobExecutionState.ALL : executionState).name()));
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
            filter.setExecutionState(nl.saxion.e6.recondition.domain.JobExecutionState.valueOf(
                    (executionState == null ? JobExecutionState.OPEN : executionState).name()));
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
    public Response listJobTechnicians(String jobId) {
        var technicians = jobService.getJobTechnicians(jobId).stream().map(user ->
                new nl.saxion.e6.recondition.api.v1.model.JobTechnician()
                        .id(user.getId()).displayName(user.getDisplayName())).toList();
        return Response.ok(technicians).build();
    }

    @Override
    public Response resolveEscalation(String jobId, EscalationResolution escalationResolution) {
        if (jobId == null || escalationResolution == null || escalationResolution.getDecision() == null) {
            return Response.status(Status.BAD_REQUEST).build();
        }

        try {
            var nextAction = jobService.resolveEscalation(jobId, escalationResolutionMapper.map(escalationResolution));
            return Response.ok(stepActionMapper.map(nextAction)).build();
        } catch (nl.saxion.e6.recondition.exceptions.NotFoundException e) {
            return Response.status(Status.NOT_FOUND).entity(e.getMessage()).build();
        } catch (WebApplicationException e) {
            throw e;
        } catch (Exception e) {
            throw new ServerErrorException("Error resolving escalation for job {}" + jobId, Status.INTERNAL_SERVER_ERROR, e);
        }
    }

}
