package nl.saxion.e6.recondition.service;

import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowFailedException;
import io.temporal.failure.ApplicationFailure;
import io.grpc.Context;
import io.temporal.client.WorkflowExecutionMetadata;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.UpdateOptions;
import io.temporal.client.WorkflowUpdateStage;
import io.temporal.common.SearchAttributes;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.domain.EscalationSummary;
import nl.saxion.e6.recondition.domain.JobExecutionStatus;
import nl.saxion.e6.recondition.domain.JobSummary;
import nl.saxion.e6.recondition.exceptions.CreateException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.exceptions.SystemException;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import nl.saxion.e6.reconditioner.workflow.EscalationResolution;
import nl.saxion.e6.reconditioner.workflow.JobSearchAttributes;
import nl.saxion.e6.reconditioner.workflow.JobStatus;
import nl.saxion.e6.reconditioner.workflow.JobStatusInfo;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflow;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflowInput;
import nl.saxion.e6.reconditioner.workflow.StepAction;
import nl.saxion.e6.reconditioner.workflow.StepSubmission;
import nl.saxion.e6.reconditioner.workflow.StepSubmissionResult;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;


@ApplicationScoped
public class JobService {
    private static final java.util.concurrent.ScheduledExecutorService STARTUP_DEADLINES =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "job-start-deadlines");
                thread.setDaemon(true);
                return thread;
            });
    @Inject
    private Logger logger;
    /*
     * The caller must be authenticated to use this service.
     */
    @Inject
    private SecurityIdentity securityIdentity;
    @Inject
    private DeviceService deviceService;
    @Inject
    private JobConfigurationSnapshotService snapshotService;
    @Inject
    private WorkflowClient workflowClient;
    @Inject
    private JobAuthorization authorization;
    @Inject
    private JobEvidenceService evidenceService;

    @ConfigProperty(name = "temporal.task-queue")
    private String temporalTaskQueue;

    /**
     * Starts a new reconditioning workflow.
     * Encapsulates WorkflowOptions, task queue, and stub execution.
     */
    public StepAction startJob(@NotNull Long deviceTypeId, @NotNull @NotBlank String deviceId) throws NotFoundException, CreateException {
        return startJob(deviceTypeId, deviceId, null);
    }

    public StepAction startJob(@NotNull Long deviceTypeId, @NotNull @NotBlank String deviceId, Long selectedOrganizationId) throws NotFoundException, CreateException {
        var caller = authorization.access(false);
        var targetOrganization = authorization.startOrganization(caller, selectedOrganizationId);
        if (logger.isDebugEnabled()) {
            logger.debug("Starting reconditioning job for deviceTypeId: {} and deviceId: {}", deviceTypeId, deviceId);
        }
        DeviceType deviceType = deviceService.findDeviceType(deviceTypeId)
                .orElseThrow(() -> new NotFoundException("Device type not found: " + deviceTypeId));
        try {
            Long operatorId = caller.getId();
            Long organizationId = targetOrganization.getId();
            // Pin in a separate transaction so the snapshot commits before the workflow starts.
            // A worker may otherwise try to load it before an enclosing transaction commits.
            Long configurationPayloadId = java.util.Objects.requireNonNull(
                    snapshotService.pin(deviceType, targetOrganization), "Configuration snapshot has no ID");
            // FIXME The job id (or workflowId) should have a business meaning for deduplication
            // FIXME Perhaps the client should create the job id
            String jobId = "job-" + UUID.randomUUID();
            ReconditionerWorkflowInput workflowInput =
                    new ReconditionerWorkflowInput(jobId, deviceTypeId, deviceId, operatorId, organizationId, configurationPayloadId);
            // Additional value available in the job listing (and for querying)
            SearchAttributes searchValues = SearchAttributes.newBuilder()
                    .set(JobSearchAttributes.JOB_STATUS, JobStatus.INITIALIZING.toString())
                    .set(JobSearchAttributes.DEVICE_ID, deviceId)
                    .set(JobSearchAttributes.DEVICE_TYPE_ID, deviceTypeId)
                    .set(JobSearchAttributes.DEVICE_FAMILY, String.format("%04d", deviceType.getDeviceFamily().getId()))
                    .set(JobSearchAttributes.OPERATOR_ID, operatorId)
                    .set(JobSearchAttributes.ORGANIZATION_ID, organizationId)
                    .build();
            WorkflowOptions options = WorkflowOptions.newBuilder()
                    .setTaskQueue(temporalTaskQueue)
                    .setWorkflowId(jobId)
                    .setTypedSearchAttributes(searchValues)
                    .build();
            ReconditionerWorkflow workflowStub =
                    workflowClient.newWorkflowStub(ReconditionerWorkflow.class, options);

            Context.CancellableContext deadline = Context.current().withDeadlineAfter(5, TimeUnit.SECONDS,
                    STARTUP_DEADLINES);
            Context previous = deadline.attach();
            try {
                WorkflowClient.start(workflowStub::run, workflowInput);
                while (!deadline.isCancelled()) {
                    try {
                        StepAction action = workflowStub.getCurrentAction();
                        if (action != null) return action;
                    } catch (io.temporal.client.WorkflowException e) {
                        if (deadline.isCancelled()) break;
                    }
                    try {
                        WorkflowStub.fromTyped(workflowStub).getResult(100, TimeUnit.MILLISECONDS, Object.class);
                        throw new JobStartupException(jobId, "WORKFLOW_FINISHED", "Workflow finished before initialization", false);
                    } catch (TimeoutException ignored) {
                        // The workflow is still running; query again until the shared deadline.
                    } catch (WorkflowFailedException e) {
                        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                            if (cause instanceof ApplicationFailure failure
                                    && ("MissingConfiguration".equals(failure.getType())
                                    || "InvalidConfiguration".equals(failure.getType()))) {
                                throw new JobStartupException(jobId, failure.getType(), failure.getOriginalMessage(), false);
                            }
                        }
                        throw new JobStartupException(jobId, "INITIALIZATION_FAILED", "Workflow initialization failed", false);
                    }
                }
                throw new JobStartupException(jobId, "START_UNCERTAIN", "Job start or initialization timed out; the job may exist", true);
            } catch (JobStartupException e) {
                throw e;
            } catch (Exception e) {
                throw new JobStartupException(jobId, "START_UNCERTAIN", "Job start or initialization could not be confirmed; the job may exist", true);
            } finally {
                deadline.detach(previous);
                deadline.cancel(null);
            }
        } catch (JobStartupException e) {
            throw e;
        } catch (NotFoundException e) {
            throw e;
        } catch (Exception e) {
            logger.error("Error starting reconditioning job", e);
            throw new CreateException("Failed to create job", e);
        }
    }

    public StepAction getCurrentStepAction (@NotBlank String jobId){
        authorization.authorizeJob(jobId, false);
        WorkflowOptions options = WorkflowOptions.newBuilder()
                    .setTaskQueue(temporalTaskQueue)
                    .setWorkflowId(jobId)
                    .build();
        ReconditionerWorkflow workflowStub =
                workflowClient.newWorkflowStub(ReconditionerWorkflow.class, options);
        return workflowStub.getCurrentAction();
    }

    /**
     * Submits an action using a stable Temporal update ID.
     */
    public StepAction submitStepAction (@NotBlank String jobId, @NotBlank String idempotencyKey,
                                        @NotNull StepSubmission submission){
        var caller = authorization.authorizeJob(jobId, false);
        evidenceService.validateReferences(jobId, submission.assetReferences());
        submission = new StepSubmission(submission.stepKey(), caller.getId(), submission.answers(),
                submission.assetReferences(), submission.operatorNotes(), submission.actionRevision());
        var options = UpdateOptions.<StepSubmissionResult>newBuilder()
                .setUpdateName("submitStepActionIdempotently")
                .setUpdateId("step-action:" + idempotencyKey)
                .setWaitForStage(WorkflowUpdateStage.COMPLETED)
                .setResultClass(StepSubmissionResult.class)
                .build();
        var result = workflowClient.newUntypedWorkflowStub(jobId).startUpdate(options, submission).getResult();
        if (result == null || result.submission() == null) {
            throw new IllegalStateException("Workflow returned an incomplete update result");
        }
        if (!result.submission().equals(submission)) {
            throw new jakarta.ws.rs.ClientErrorException("Idempotency key was already used with a different submission", 409);
        }
        if (result.errorType() != null) {
            String message = result.errorMessage();
            boolean conflict = "ActionInProgress".equals(result.errorType())
                    || (message != null && (message.startsWith("Cannot submit action")
                    || message.startsWith("Submission does not match the current")
                    || message.startsWith("Rule evidence cannot be stored")));
            throw new jakarta.ws.rs.ClientErrorException(message, conflict ? 409 : 400);
        }
        if (result.action() == null) {
            throw new IllegalStateException("Workflow returned an incomplete update result");
        }
        return result.action();
    }

    /**
     * Queries workflow execution for current state.
     */
    public JobStatusInfo getJobStatusInfo (@NotBlank String jobId){
        authorization.authorizeJob(jobId, false);
        ReconditionerWorkflow workflowStub =
                workflowClient.newWorkflowStub(ReconditionerWorkflow.class, jobId);
        return workflowStub.getStatusInfo();
    }

    public JobExecutionStatus mapExecutionStatus(WorkflowExecutionStatus temporalStatus) {
        if (temporalStatus == null) {
            return JobExecutionStatus.UNKNOWN;
        }

        return switch (temporalStatus) {
            case WORKFLOW_EXECUTION_STATUS_RUNNING -> JobExecutionStatus.RUNNING;
            case WORKFLOW_EXECUTION_STATUS_COMPLETED -> JobExecutionStatus.COMPLETED;
            case WORKFLOW_EXECUTION_STATUS_FAILED -> JobExecutionStatus.FAILED;
            case WORKFLOW_EXECUTION_STATUS_CANCELED -> JobExecutionStatus.CANCELED;
            case WORKFLOW_EXECUTION_STATUS_TERMINATED -> JobExecutionStatus.TERMINATED;
            case WORKFLOW_EXECUTION_STATUS_CONTINUED_AS_NEW -> JobExecutionStatus.CONTINUED_AS_NEW;
            case WORKFLOW_EXECUTION_STATUS_TIMED_OUT -> JobExecutionStatus.TIMED_OUT;
            case WORKFLOW_EXECUTION_STATUS_PAUSED -> JobExecutionStatus.PAUSED;
            default -> JobExecutionStatus.UNSPECIFIED;
        };
    }

    private JobSummary mapJobSummary(WorkflowExecutionMetadata meta) {
        var js = new JobSummary();
        js.setJobId(meta.getExecution().getWorkflowId());
        js.setExecutionStatus(mapExecutionStatus(meta.getStatus()));
        js.setStartTime(meta.getStartTime());
        js.setExecuteTime(meta.getExecutionTime());
        js.setCloseTime(meta.getCloseTime());
        String jobStatus = meta.getTypedSearchAttributes()
                .get(JobSearchAttributes.JOB_STATUS);
        js.setJobStatus(jobStatus != null ? JobStatus.valueOf(jobStatus) : null);
        js.setDeviceId(meta.getTypedSearchAttributes()
                .get(JobSearchAttributes.DEVICE_ID));
        js.setDeviceTypeId(meta.getTypedSearchAttributes()
                .get(JobSearchAttributes.DEVICE_TYPE_ID));
        js.setDeviceFamily(meta.getTypedSearchAttributes()
                .get(JobSearchAttributes.DEVICE_FAMILY));
        js.setAssignedOperatorId(meta.getTypedSearchAttributes()
                .get(JobSearchAttributes.OPERATOR_ID));
        js.setOrganizationId(meta.getTypedSearchAttributes()
                .get(JobSearchAttributes.ORGANIZATION_ID));
        return js;
    }

    private String buildQuery(JobFilter filter) {
        StringBuilder queryBuilder = new StringBuilder(String.format("WorkflowType = '%s'", ReconditionerWorkflow.class.getSimpleName()));
        if (filter.getExecutionStatus() != null && !filter.getExecutionStatus().isEmpty()) {
            queryBuilder.append(" AND ExecutionStatus IN (");
            queryBuilder.append(filter.getExecutionStatus().stream()
                    .map(status -> "'" + switch (status) {
                        case RUNNING -> "Running";
                        case COMPLETED -> "Completed";
                        case FAILED -> "Failed";
                        case CANCELED -> "Canceled";
                        case TERMINATED -> "Terminated";
                        case CONTINUED_AS_NEW -> "ContinuedAsNew";
                        case TIMED_OUT -> "TimedOut";
                        case PAUSED -> "Paused";
                        case UNSPECIFIED -> "Unspecified";
                        case UNKNOWN -> "Unknown";
                    } + "'")
                    .collect(Collectors.joining(",")));
            queryBuilder.append(")");
        }
        if (filter.getStatus() != null && !filter.getStatus().isEmpty()) {
            queryBuilder.append(" AND JobStatus IN (");
            queryBuilder.append(filter.getStatus().stream()
                    .map(status -> "'" + status.name() + "'")
                    .collect(Collectors.joining(",")));
            queryBuilder.append(")");
        }
        if (filter.getOperatorId() != null) {
            queryBuilder.append(" AND OperatorId = '");
            queryBuilder.append(filter.getOperatorId());
            queryBuilder.append("'");
        }
        if (filter.getOrganizationId() != null) {
            queryBuilder.append(" AND OrganizationId = '");
            queryBuilder.append(filter.getOrganizationId());
            queryBuilder.append("'");
        }
        if (filter.getEscalated() != null && filter.getEscalated()) {
            queryBuilder.append(" AND JobStatus IN (");
            Arrays.stream(JobStatus.getEscalatedValues()).forEach(status -> {
                queryBuilder.append("'");
                queryBuilder.append(status.name());
                queryBuilder.append("',");
            });
            // Remove trailing comma
            queryBuilder.setLength(queryBuilder.length() - 1);
            queryBuilder.append(")");
        }
        return queryBuilder.toString();
    }
    /**
     * Queries visibility store and aggregates workflow state into domain summaries.
     */
    public PagedResult<JobSummary> listJobs (@NotNull @Valid JobFilter filter, @NotNull Cursor cursor){
        authorization.scope(filter, false);
        int pageIndex = cursor.getOffset();
        int pageSize = cursor.getMaxResults();

        try {
            // Build visibility query based on filters
            String query = buildQuery(filter);
            long totalCount = workflowClient.countWorkflows(query).getCount();

            if (totalCount == 0) {
                return new PagedResult<>(null, cursor, totalCount);
            }
            // This method does not support an offset, we simulate it here, but actually evermore jobs are fetched first!
            List<JobSummary> jobs = workflowClient.listExecutions(query)
                    .skip((long) pageIndex * pageSize)
                    .limit(pageSize)
                    .map(this::mapJobSummary)
                    .toList();
            return new PagedResult<>(jobs, cursor, totalCount);
            // Alternative: Low-Level gRPC Paging (Token-Based Pagination). That is for later to find out if ever necessary.
        } catch (Exception e) {
            throw new SystemException("Error retrieving job list", e);
        }
    }

    private EscalationSummary mapEscalationSummary(JobSummary job, JobStatusInfo info) {
        var es = new EscalationSummary(job);
        es.setJobStatus(info.status());
        // FIXME Need more information about the escalated job
        return es;
    }

    public PagedResult<EscalationSummary> listEscalations (@NotNull @Valid JobFilter filter, @NotNull Cursor cursor) {
        authorization.scope(filter, true);
        filter.setEscalated(true);
        var jobs = listJobs(filter, cursor);
        try {
            var escalations = jobs.getData().stream()
                    .map(job -> {
                        var info = getJobStatusInfo(job.getJobId());
                        return mapEscalationSummary(job, info);
                    })
                    .toList();
            return new PagedResult<>(escalations, cursor, jobs.getTotalCount());
        } catch (jakarta.ws.rs.WebApplicationException e) {
            throw e;
        } catch (Exception e) {
            throw new SystemException("Error retrieving escalation list", e);
        }
    }

    /**
     * Resolves a supervisor escalation for a blocked workflow.
     */
    public StepAction resolveEscalation (@NotBlank String jobId, @NotNull EscalationResolution resolution){
        var caller = authorization.authorizeJob(jobId, true);
        resolution = new EscalationResolution(caller.getId(), resolution.decision(), resolution.justificationText());
        try {
            ReconditionerWorkflow workflowStub =
                    workflowClient.newWorkflowStub(ReconditionerWorkflow.class, jobId);
            workflowStub.resolveEscalation(resolution);
            return workflowStub.getCurrentAction();
        } catch (Exception e) {
            throw new SystemException("Error resolving escalation for job " + jobId, e);
        }
    }

}
