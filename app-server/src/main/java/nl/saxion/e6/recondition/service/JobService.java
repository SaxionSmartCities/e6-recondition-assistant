package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.projection.EscalationSummary;
import nl.saxion.e6.recondition.domain.JobExecutionStatus;
import nl.saxion.e6.recondition.domain.projection.JobSummary;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.exceptions.CreateException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import nl.saxion.e6.reconditioner.workflow.EscalationResolution;
import nl.saxion.e6.reconditioner.workflow.JobStatus;
import nl.saxion.e6.reconditioner.workflow.JobStatusInfo;
import nl.saxion.e6.reconditioner.workflow.StepAction;
import nl.saxion.e6.reconditioner.workflow.StepSubmission;
import nl.saxion.e6.reconditioner.workflow.WorkflowConfig;
import org.slf4j.Logger;

import java.util.List;
import java.util.Optional;
import java.util.UUID;


@ApplicationScoped
public class JobService {
    @Inject private nl.saxion.e6.recondition.repository.JobDao jobs;
    @Inject private nl.saxion.e6.recondition.repository.DeviceDao devices;
    @Inject private nl.saxion.e6.recondition.repository.JobHistoryDao history;
    @Inject private JobAuditService audit;
    private final com.fasterxml.jackson.databind.ObjectMapper json = new com.fasterxml.jackson.databind.ObjectMapper();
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
    private JobAuthorization authorization;
    @Inject
    private JobEvidenceService evidenceService;


    public record StartTarget(Organization organization, DeviceType deviceType) {}

    /** Resolve and authorize the target before the resource pins its configuration. */
    @jakarta.transaction.Transactional
    public StartTarget resolveStartTarget(Long deviceTypeId, Long organizationId) throws NotFoundException {
        var caller = authorization.access(false);
        var organization = authorization.startOrganization(caller, organizationId);
        var deviceType = deviceService.findDeviceType(deviceTypeId)
                .orElseThrow(() -> new NotFoundException("Device type not found: " + deviceTypeId));
        return new StartTarget(organization, deviceType);
    }

    /** Authorizes access before exposing a job's immutable snapshot ID. */
    @jakarta.transaction.Transactional
    public long getPinnedConfigurationPayloadId(String jobId, boolean technician) {
        var caller = authorization.access(technician);
        var job = authorization.job(jobId, false);
        authorization.authorizeOwner(caller, job);
        return job.getConfigurationPayloadId();
    }

    /** Checks an authorized retry before the resource reads or decodes the snapshot. */
    @jakarta.transaction.Transactional
    public Optional<StepAction> findStepActionReplay(String jobId, String key, StepSubmission submission) {
        var caller = authorization.access(false);
        var job = authorization.job(jobId, false);
        authorization.authorizeOwner(caller, job);
        return replay(job, key, normalizedSubmission(key, submission, caller));
    }


    /** Internal resource contract: config must have been decoded from the supplied snapshot ID. */
    @jakarta.transaction.Transactional(rollbackOn = Exception.class)
    public StepAction startJob(@NotNull Long deviceTypeId, @NotNull @NotBlank String deviceId, Long selectedOrganizationId,
                               long payloadId, @NotNull WorkflowConfig config) throws NotFoundException, CreateException {
        var caller = authorization.access(false);
        var targetOrganization = authorization.startOrganization(caller, selectedOrganizationId);
        deviceService.findDeviceType(deviceTypeId)
                .orElseThrow(() -> new NotFoundException("Device type not found: " + deviceTypeId));
        if (payloadId <= 0) throw new jakarta.ws.rs.BadRequestException("Invalid configuration snapshot ID");
        UUID id = UUID.randomUUID();
        var state = ReconditionerTransitions.start(id.toString(), requireConfig(config));
        var device = devices.register(targetOrganization.getId(), deviceId, deviceTypeId);
        var job = new nl.saxion.e6.recondition.domain.entity.Job(id, targetOrganization.getId(), device.getId(),
                caller.getId(), payloadId, state.status().name(), java.time.OffsetDateTime.now());
        store(job, state);
        jobs.save(job);
        audit.appendHuman(job, caller, "JOB_STARTED", write(state.action()));
        return state.action();
    }

    @jakarta.transaction.Transactional
    public StepAction getCurrentStepAction (@NotBlank String jobId){
        authorization.authorizeJob(jobId, false);
        return state(authorization.job(jobId, false)).action();
    }


    /** Internal resource contract: config must have been decoded from the supplied snapshot ID. */
    @jakarta.transaction.Transactional(rollbackOn = Exception.class)
    public StepAction submitStepAction(String jobId, String idempotencyKey, StepSubmission submission,
                                       long payloadId, WorkflowConfig config) {
        var caller = authorization.access(false);
        var job = authorization.job(jobId, true);
        authorization.authorizeOwner(caller, job);
        checkPayloadId(job, payloadId);
        submission = normalizedSubmission(idempotencyKey, submission, caller);
        String fingerprint = fingerprint(submission);
        var existing = replay(job, idempotencyKey, submission);
        if (existing.isPresent()) return existing.get();
        evidenceService.validateReferences(jobId, submission.assetReferences());
        var previous = state(job);
        ReconditionerTransitions.State next;
        try {
            next = ReconditionerTransitions.submit(requireConfig(config), previous, submission);
        } catch (IllegalArgumentException e) {
            throw new jakarta.ws.rs.ClientErrorException(e.getMessage(), e.getMessage().startsWith("Stale") ? 409 : 400);
        } catch (IllegalStateException e) {
            throw new jakarta.ws.rs.ClientErrorException(e.getMessage(), 409);
        }
        var steps = history.steps(job.getId());
        var step = new nl.saxion.e6.recondition.domain.entity.JobStep(job.getId(), previous.action().stepKey(), steps.size(), write(previous.action()));
        history.saveStep(step);
        history.appendAttempt(new nl.saxion.e6.recondition.domain.entity.JobAttempt(step.getId(), previous.action().actionRevision(),
                write(submission.answers()), submission.operatorNotes(), write(submission.assetReferences()), write(next.action()),
                caller.getId(), java.time.OffsetDateTime.now()));
        if (next.status() == JobStatus.AWAITING_SUPERVISOR)
            history.appendEscalation(new nl.saxion.e6.recondition.domain.entity.JobEscalationHistory(job.getId(), "ESCALATED", write(next.action()), caller.getId(), java.time.OffsetDateTime.now()));
        store(job, next);
        history.saveResult(new nl.saxion.e6.recondition.domain.entity.JobIdempotencyResult(job.getId(), idempotencyKey, fingerprint, write(next.action())));
        audit.appendHuman(job, caller, "STEP_SUBMITTED", write(submission));
        return next.action();
    }

    /**
     * Returns the current persisted state.
     */
    @jakarta.transaction.Transactional
    public JobStatusInfo getJobStatusInfo (@NotBlank String jobId){
        authorization.authorizeJob(jobId, false);
        var state = state(authorization.job(jobId, false));
        return new JobStatusInfo(jobId, state.status(), state.action().stepKey(), state.completed(), null);
    }

    private JobSummary mapJobSummary(Object[] row) {
        var job = (nl.saxion.e6.recondition.domain.entity.Job) row[0];
        var device = (nl.saxion.e6.recondition.domain.entity.Device) row[1];
        var summary = new JobSummary();
        var status = JobStatus.valueOf(job.getStatus());
        summary.setJobId(job.getId().toString());
        summary.setJobStatus(status);
        summary.setExecutionStatus(switch (status) {
            case COMPLETED, SCRAPPED -> JobExecutionStatus.COMPLETED;
            case FAILED -> JobExecutionStatus.FAILED;
            default -> JobExecutionStatus.RUNNING;
        });
        summary.setStartTime(job.getCreatedAt().toInstant());
        summary.setDeviceId(device.getIdentifier());
        summary.setDeviceTypeId(device.getDeviceTypeId());
        summary.setAssignedOperatorId(job.getOperatorId());
        summary.setOrganizationId(job.getOrganizationId());
        return summary;
    }

    @jakarta.transaction.Transactional
    public PagedResult<JobSummary> listJobs(@NotNull @Valid JobFilter filter, @NotNull Cursor cursor) {
        authorization.scope(filter, false);
        long count = jobs.countQueue(filter, false);
        return new PagedResult<>(jobs.queue(filter, cursor, false).stream().map(this::mapJobSummary).toList(), cursor, count);
    }

    @jakarta.transaction.Transactional
    public PagedResult<EscalationSummary> listEscalations(@NotNull @Valid JobFilter filter, @NotNull Cursor cursor) {
        authorization.scope(filter, true);
        long count = jobs.countQueue(filter, true);
        var results = jobs.queue(filter, cursor, true).stream().map(row -> {
            var event = (nl.saxion.e6.recondition.domain.entity.JobEscalationHistory) row[2];
            var summary = new EscalationSummary(mapJobSummary(row));
            summary.setEscalatedAt(event.getRecordedAt().toInstant());
            return summary;
        }).toList();
        return new PagedResult<>(results, cursor, count);
    }


    /** Internal resource contract: config must have been decoded from the supplied snapshot ID. */
    @jakarta.transaction.Transactional(rollbackOn = Exception.class)
    public StepAction resolveEscalation(String jobId, EscalationResolution resolution, long payloadId, WorkflowConfig config) {
        var caller = authorization.access(true);
        var job = authorization.job(jobId, true);
        authorization.authorizeOwner(caller, job);
        checkPayloadId(job, payloadId);
        if (resolution == null) throw new jakarta.ws.rs.BadRequestException("Resolution required");
        resolution = new EscalationResolution(caller.getId(), resolution.decision(), resolution.justificationText());
        var previous = state(job);
        if (previous.status() != JobStatus.AWAITING_SUPERVISOR)
            throw new jakarta.ws.rs.ClientErrorException("Job is not awaiting supervisor", 409);
        var next = ReconditionerTransitions.resolve(requireConfig(config), previous, resolution);
        if (next.equals(previous)) throw new jakarta.ws.rs.BadRequestException("Invalid resolution");
        history.appendEscalation(new nl.saxion.e6.recondition.domain.entity.JobEscalationHistory(job.getId(), "RESOLVED", write(resolution), caller.getId(), java.time.OffsetDateTime.now()));
        store(job, next);
        audit.appendHuman(job, caller, "ESCALATION_RESOLVED", write(resolution));
        return next.action();
    }

    private void store(nl.saxion.e6.recondition.domain.entity.Job job, ReconditionerTransitions.State state) {
        job.setCursor(write(state));
        job.setStatus(state.status().name());
        job.setCurrentAction(write(state.action()));
        job.setActionRevision(state.action().actionRevision());
        job.setEscalationContext(state.status() == JobStatus.AWAITING_SUPERVISOR ? write(state.action()) : null);
    }

    private ReconditionerTransitions.State state(nl.saxion.e6.recondition.domain.entity.Job job) {
        return read(job.getCursor(), ReconditionerTransitions.State.class);
    }

    private void checkPayloadId(nl.saxion.e6.recondition.domain.entity.Job job, long payloadId) {
        if (job.getConfigurationPayloadId() != payloadId)
            throw new jakarta.ws.rs.ClientErrorException("Configuration snapshot mismatch", 409);
    }

    private WorkflowConfig requireConfig(WorkflowConfig config) {
        if (config == null) throw new jakarta.ws.rs.BadRequestException("Configuration required");
        return config;
    }

    private StepSubmission normalizedSubmission(String key, StepSubmission submission, User caller) {
        if (key == null || key.isBlank() || key.length() > 255 || submission == null)
            throw new jakarta.ws.rs.BadRequestException("Invalid submission or idempotency key");
        return new StepSubmission(submission.stepKey(), caller.getId(), submission.answers(),
                submission.assetReferences(), submission.operatorNotes(), submission.actionRevision());
    }

    private Optional<StepAction> replay(nl.saxion.e6.recondition.domain.entity.Job job, String key, StepSubmission submission) {
        var existing = history.result(job.getId(), key);
        if (existing.isEmpty()) return Optional.empty();
        if (!existing.get().getRequestFingerprint().equals(fingerprint(submission)))
            throw new jakarta.ws.rs.ClientErrorException("Idempotency key already used", 409);
        return Optional.of(read(existing.get().getResponse(), StepAction.class));
    }


    private String write(Object value) {
        try { return json.writeValueAsString(value); }
        catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException("Cannot serialize job state", e); }
    }

    private <T> T read(String value, Class<T> type) {
        try { return json.readValue(value, type); }
        catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException("Cannot read job state", e); }
    }

    private String fingerprint(StepSubmission submission) {
        try {
            var canonical = json.copy().configure(com.fasterxml.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
            byte[] data = canonical.writeValueAsBytes(submission);
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data));
        } catch (com.fasterxml.jackson.core.JsonProcessingException | java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("Cannot fingerprint submission", e);
        }
    }

}
