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
import nl.saxion.e6.recondition.domain.workflow.EscalationResolution;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.workflow.JobStatusInfo;
import nl.saxion.e6.recondition.domain.workflow.StepAction;
import nl.saxion.e6.recondition.domain.workflow.StepSubmission;
import nl.saxion.e6.recondition.domain.workflow.WorkflowConfig;
import org.slf4j.Logger;

import java.util.Optional;
import java.util.UUID;


@ApplicationScoped
public class JobService {
    @Inject private nl.saxion.e6.recondition.repository.JobDao jobs;
    @Inject private nl.saxion.e6.recondition.repository.DeviceDao devices;
    @Inject private nl.saxion.e6.recondition.repository.JobHistoryDao history;
    @Inject private nl.saxion.e6.recondition.repository.UserDao users;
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
    @Inject
    private ConfigurationService configurationService;

    @jakarta.transaction.Transactional(rollbackOn = Exception.class)
    public StepAction startJob(Long deviceTypeId, String deviceId, Long organizationId) throws NotFoundException, CreateException {
        var caller = authorization.access(false);
        var organization = authorization.startOrganization(caller, organizationId);
        var deviceType = deviceService.findDeviceType(deviceTypeId)
                .orElseThrow(() -> new NotFoundException("Device type not found: " + deviceTypeId));
        var payload = configurationService.getEffectiveConfigurationPayload(deviceType, organization);
        if (payload.getId() == null || payload.getId() <= 0)
            throw new jakarta.ws.rs.BadRequestException("Invalid configuration snapshot ID");
        var config = decodeSnapshot(payload.getPayload());
        return start(caller, organization, deviceTypeId, deviceId, payload.getId(), config);
    }

    @jakarta.transaction.Transactional(rollbackOn = Exception.class)
    public StepAction submitStepAction(String jobId, String key, StepSubmission submission) throws NotFoundException {
        var caller = authorization.access(false);
        var job = authorization.job(jobId, true);
        authorization.authorizeOwner(caller, job);
        authorization.requireLegacyJob(job);
        var existing = replay(job, key, normalizedSubmission(key, submission, caller));
        if (existing.isPresent()) return existing.get();
        var config = loadSnapshot(job.getConfigurationPayloadId());
        return submit(jobId, key, submission, caller, job, config);
    }

    @jakarta.transaction.Transactional(rollbackOn = Exception.class)
    public StepAction resolveEscalation(String jobId, EscalationResolution resolution) throws NotFoundException {
        var caller = authorization.access(true);
        var job = authorization.job(jobId, true);
        authorization.authorizeOwner(caller, job);
        authorization.requireLegacyJob(job);
        var config = loadSnapshot(job.getConfigurationPayloadId());
        return resolve(resolution, caller, job, config);
    }

    @jakarta.transaction.Transactional(rollbackOn = Exception.class)
    public StepAction changeHold(String jobId, String key, Long revision, String reason, boolean resume) {
        var caller = authorization.access(false);
        var job = authorization.job(jobId, true);
        authorization.authorizeOwner(caller, job);
        authorization.requireLegacyJob(job);
        if (key == null || key.isBlank() || key.length() > 255 || revision == null)
            throw new jakarta.ws.rs.BadRequestException("Idempotency key and action revision required");
        var command = new HoldCommand(resume ? "RESUME" : "PAUSE", revision, reason, caller.getId());
        String hash = fingerprint(command);
        var existing = history.result(job.getId(), key);
        if (existing.isPresent()) {
            if (!existing.get().getRequestFingerprint().equals(hash))
                throw new jakarta.ws.rs.ClientErrorException("Idempotency key already used", 409);
            return read(existing.get().getResponse(), StepAction.class);
        }
        ReconditionerTransitions.State next;
        try {
            var previous = state(job);
            next = resume ? ReconditionerTransitions.resume(previous, revision) : ReconditionerTransitions.pause(previous, revision);
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new jakarta.ws.rs.ClientErrorException(e.getMessage(), 409);
        }
        store(job, next);
        history.saveResult(new nl.saxion.e6.recondition.domain.entity.JobIdempotencyResult(job.getId(), key, hash, write(next.action())));
        audit.appendHuman(job, caller, resume ? "JOB_RESUMED" : "JOB_PAUSED", write(command));
        return next.action();
    }

    private record HoldCommand(String operation, Long actionRevision, String reason, Long actorId) {}

    private WorkflowConfig loadSnapshot(long id) throws NotFoundException {
        return decodeSnapshot(configurationService.getConfigurationPayloadById(id).getPayload());
    }

    private WorkflowConfig decodeSnapshot(String payload) {
        try {
            var mapper = json.copy()
                    .disable(com.fasterxml.jackson.databind.MapperFeature.ALLOW_COERCION_OF_SCALARS)
                    .disable(com.fasterxml.jackson.databind.DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                    .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                    .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                    .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
            var snapshot = mapper.readValue(payload, nl.saxion.e6.recondition.service.dto.EffectiveConfiguration.class);
            nl.saxion.e6.recondition.mapping.WorkflowConfigValidator.validateSnapshot(snapshot);
            return snapshot.workflowConfig();
        } catch (com.fasterxml.jackson.core.JsonProcessingException | IllegalArgumentException e) {
            throw new jakarta.ws.rs.ClientErrorException("Invalid configuration snapshot", 422, e);
        }
    }


    private StepAction start(User caller, Organization targetOrganization, Long deviceTypeId, String deviceId,
                             long payloadId, WorkflowConfig config) throws CreateException {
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

    @jakarta.transaction.Transactional
    public java.util.List<User> getJobTechnicians(String jobId) {
        var caller = authorization.access(false);
        var job = authorization.job(jobId, false);
        authorization.authorizeOwner(caller, job);
        return users.findActiveTechnicians(job.getOrganizationId());
    }


    private StepAction submit(String jobId, String idempotencyKey, StepSubmission submission, User caller,
                              nl.saxion.e6.recondition.domain.entity.Job job, WorkflowConfig config) {
        submission = normalizedSubmission(idempotencyKey, submission, caller);
        String fingerprint = fingerprint(submission);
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
        if (previous.action().reviewHandoff() != null) {
            var action = next.action();
            action = new StepAction(action.jobId(), action.stepKey(), action.displayName(), action.instructionText(),
                    action.stepType(), action.required(), action.photoRequired(), action.rules(), action.status(),
                    action.completionMessage(), action.actionRevision(), action.currentSectionKey(), action.currentSection(),
                    previous.action().reviewHandoff());
            next = new ReconditionerTransitions.State(next.jobId(), next.section(), next.rule(), next.corrective(),
                    next.retest(), next.completed(), next.status(), action, next.sectionCompleted());
        }
        var steps = history.steps(job.getId());
        var step = new nl.saxion.e6.recondition.domain.entity.JobStep(job.getId(), previous.action().stepKey(), steps.size(), write(previous.action()));
        history.saveStep(step);
        history.appendAttempt(new nl.saxion.e6.recondition.domain.entity.JobAttempt(step.getId(), previous.action().actionRevision(),
                write(submission.answers()), submission.operatorNotes(), write(submission.assetReferences()), write(next.action()),
                caller.getId(), java.time.OffsetDateTime.now()));
        if (java.util.List.of(JobStatus.AWAITING_SUPERVISOR, JobStatus.SAFETY_STOP, JobStatus.ESCALATED).contains(next.status()))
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
        return new JobStatusInfo(jobId, state.status(), state.action().stepKey(), state.completed(), null,
                state.action().currentSectionKey(), state.action().currentSection());
    }

    private JobSummary mapJobSummary(Object[] row) {
        var job = (nl.saxion.e6.recondition.domain.entity.Job) row[0];
        var device = (nl.saxion.e6.recondition.domain.entity.Device) row[1];
        var summary = new JobSummary();
        var status = JobStatus.valueOf(job.getStatus());
        summary.setJobId(job.getId().toString());
        summary.setJobStatus(status);
        summary.setExecutionStatus(switch (status) {
            case COMPLETED, SCRAPPED, REJECTED -> JobExecutionStatus.COMPLETED;
            case FAILED -> JobExecutionStatus.FAILED;
            default -> JobExecutionStatus.RUNNING;
        });
        summary.setStartTime(job.getCreatedAt().toInstant());
        summary.setDeviceId(device.getIdentifier());
        summary.setDeviceTypeId(device.getDeviceTypeId());
        summary.setAssignedOperatorId(job.getOperatorId());
        summary.setOrganizationId(job.getOrganizationId());
        if (job.getCursor() != null) {
            var action = state(job).action();
            if (action != null) {
                summary.setCurrentSectionKey(action.currentSectionKey());
                summary.setCurrentSection(action.currentSection());
            }
        }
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


    private StepAction resolve(EscalationResolution resolution, User caller,
                               nl.saxion.e6.recondition.domain.entity.Job job, WorkflowConfig config) {
        if (resolution == null) throw new jakarta.ws.rs.BadRequestException("Resolution required");
        resolution = new EscalationResolution(caller.getId(), resolution.decision(), resolution.justificationText(), resolution.operatorInstructions());
        var previous = state(job);
        if (!java.util.List.of(JobStatus.AWAITING_SUPERVISOR, JobStatus.SAFETY_STOP, JobStatus.ESCALATED).contains(previous.status()))
            throw new jakarta.ws.rs.ClientErrorException("Job is not awaiting supervisor", 409);
        var next = ReconditionerTransitions.resolve(requireConfig(config), previous, resolution);
        if (next.equals(previous)) throw new jakarta.ws.rs.BadRequestException("Invalid resolution");
        var action = next.action();
        action = new StepAction(action.jobId(), action.stepKey(), action.displayName(), action.instructionText(),
                action.stepType(), action.required(), action.photoRequired(), action.rules(), action.status(),
                action.completionMessage(), action.actionRevision(), action.currentSectionKey(), action.currentSection(), resolution);
        next = new ReconditionerTransitions.State(next.jobId(), next.section(), next.rule(), next.corrective(),
                next.retest(), next.completed(), next.status(), action, next.sectionCompleted());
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
        job.setEscalationContext(java.util.List.of(JobStatus.AWAITING_SUPERVISOR, JobStatus.SAFETY_STOP, JobStatus.ESCALATED).contains(state.status()) ? write(state.action()) : null);
    }

    private ReconditionerTransitions.State state(nl.saxion.e6.recondition.domain.entity.Job job) {
        return read(job.getCursor(), ReconditionerTransitions.State.class);
    }

    private WorkflowConfig requireConfig(WorkflowConfig config) {
        if (config == null) throw new jakarta.ws.rs.BadRequestException("Configuration required");
        return config;
    }

    private StepSubmission normalizedSubmission(String key, StepSubmission submission, User caller) {
        if (key == null || key.isBlank() || key.length() > 255 || submission == null)
            throw new jakarta.ws.rs.BadRequestException("Invalid submission or idempotency key");
        return new StepSubmission(submission.stepKey(), caller.getId(), submission.answers(),
                submission.assetReferences(), submission.operatorNotes(), submission.actionRevision(),
                submission.hazardReported(), submission.unacceptableResponse());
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

    private String fingerprint(Object submission) {
        try {
            var canonical = json.copy().configure(com.fasterxml.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
            byte[] data = canonical.writeValueAsBytes(submission);
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data));
        } catch (com.fasterxml.jackson.core.JsonProcessingException | java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("Cannot fingerprint submission", e);
        }
    }

}
