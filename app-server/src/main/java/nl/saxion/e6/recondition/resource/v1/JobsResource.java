package nl.saxion.e6.recondition.resource.v1;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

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
import nl.saxion.e6.recondition.mapping.WorkflowConfigMapper;
import nl.saxion.e6.recondition.service.ConfigurationService;
import nl.saxion.e6.recondition.service.JobConfigurationSnapshotService;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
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
    @Inject private JobConfigurationSnapshotService snapshotService;
    @Inject private ConfigurationService configurationService;
    @Inject private ObjectMapper objectMapper;
    @Inject private WorkflowConfigMapper workflowConfigMapper;
    @Inject
    StepActionMapper stepActionMapper;
    @Inject
    PageMapper pageMapper;
    @Inject
    EscalationResolutionMapper escalationResolutionMapper;

    private WorkflowConfig loadConfiguration(long payloadId) throws nl.saxion.e6.recondition.exceptions.NotFoundException {
        String payload = configurationService.getConfigurationPayloadById(payloadId).getPayload();
        try {
            var version = objectMapper.readValue(payload, nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion.class);
            var config = workflowConfigMapper.toWorkflowConfig(version);
            if (config == null) {
                throw new IllegalArgumentException("Configuration must not be null");
            }
            return config;
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new WebApplicationException("Invalid configuration snapshot", e, 422);
        }
    }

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
            var target = jobService.resolveStartTarget(startJobRequest.getDeviceTypeId(), startJobRequest.getOrganizationId());
            long payloadId = snapshotService.pin(target.deviceType(), target.organization());
            var configuration = loadConfiguration(payloadId);
            var stepAction = jobService.startJob(startJobRequest.getDeviceTypeId(), startJobRequest.getDeviceIdentifier(), startJobRequest.getOrganizationId(), payloadId, configuration);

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
            nl.saxion.e6.recondition.domain.workflow.StepSubmission domainSubmission =
                    new nl.saxion.e6.recondition.domain.workflow.StepSubmission(
                            stepSubmission.getStepKey(),
                            stepSubmission.getOperatorId(),
                            stepSubmission.getAnswers(),
                            stepSubmission.getAssetReferences(),
                            stepSubmission.getOperatorNotes(),
                            stepSubmission.getActionRevision());
            var replay = jobService.findStepActionReplay(jobId, idempotencyKey, domainSubmission);
            if (replay.isPresent()) {
                return Response.ok(stepActionMapper.map(replay.get())).build();
            }
            long payloadId = jobService.getPinnedConfigurationPayloadId(jobId, false);
            var nextAction = jobService.submitStepAction(jobId, idempotencyKey, domainSubmission,
                    payloadId, loadConfiguration(payloadId));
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
    public Response resolveEscalation(String jobId, EscalationResolution escalationResolution) {
        if (jobId == null || escalationResolution == null || escalationResolution.getDecision() == null) {
            return Response.status(Status.BAD_REQUEST).build();
        }

        try {
            long payloadId = jobService.getPinnedConfigurationPayloadId(jobId, true);
            var nextAction = jobService.resolveEscalation(jobId, escalationResolutionMapper.map(escalationResolution),
                    payloadId, loadConfiguration(payloadId));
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
