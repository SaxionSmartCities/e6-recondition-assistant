package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.ForbiddenException;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceCorrection;
import nl.saxion.e6.recondition.repository.WorkflowEvidenceCorrectionDao;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceWaiver;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.DeviceDao;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.JobStartRequestDao;
import nl.saxion.e6.recondition.repository.WorkflowEvidenceRequirementDao;
import nl.saxion.e6.recondition.repository.WorkflowEvidenceResolutionRequestDao;
import nl.saxion.e6.recondition.repository.WorkflowEvidenceWaiverDao;
import nl.saxion.e6.recondition.repository.UserDao;

/** Transactional application boundary for the linear workflow. */
@ApplicationScoped
public class JobWorkflowApplicationService {
  @Inject JobAuthorization authorization;
  @Inject DeviceService deviceService;
  @Inject DeviceDao devices;
  @Inject JobDao jobs;
  @Inject UserDao users;
  @Inject JobRevisionBoundary revisions;
  @Inject
  JobStartRequestDao startIdempotency;
  @Inject WorkflowSnapshotResolver resolver;
  @Inject
  WorkflowAvailabilityChecker availabilityResolver;
  @Inject
  JobWorkflowPersistence runtime;
  @Inject ConfigurationPayloadDao payloads;
  @Inject JobAuditService audit;
  @Inject ObjectMapper json;
  @Inject WorkflowEvidenceAssociationService evidence;
  @Inject WorkflowEvidenceRequirementDao requirements;
  @Inject WorkflowEvidenceResolutionRequestDao resolutionRequests;
  @Inject WorkflowEvidenceWaiverDao waivers;
  @Inject WorkflowEvidenceCorrectionDao corrections;

  public record Result(Long jobId, long configurationPayloadId, JobWorkflowPersistence.State state,
                        List<JobWorkflowPersistence.Event> history, WorkflowExecution.Priority safetyEscalationPriority,
                        WorkflowExecution.Priority escalationPriority, String statusInstruction,
                        String handlingInstructions) {
    public Result(Long jobId, long configurationPayloadId, JobWorkflowPersistence.State state, List<JobWorkflowPersistence.Event> history,
        WorkflowExecution.Priority safetyEscalationPriority, WorkflowExecution.Priority escalationPriority, String statusInstruction) {
      this(jobId, configurationPayloadId, state, history, safetyEscalationPriority, escalationPriority, statusInstruction, null);
    }
    public Result(Long jobId, long configurationPayloadId, JobWorkflowPersistence.State state, List<JobWorkflowPersistence.Event> history,
        WorkflowExecution.Priority safetyEscalationPriority, WorkflowExecution.Priority escalationPriority) {
      this(jobId, configurationPayloadId, state, history, safetyEscalationPriority, escalationPriority, null, null);
    }
    public Result(Long jobId, long configurationPayloadId, JobWorkflowPersistence.State state, List<JobWorkflowPersistence.Event> history,
        WorkflowExecution.Priority safetyEscalationPriority) {
      this(jobId, configurationPayloadId, state, history, safetyEscalationPriority, safetyEscalationPriority, null, null);
    }
  }

  public record EvidenceRequirement(long id, long eventId, EvidenceContext context,
      WorkflowCursor cursor, String disposition) {}
  public record EvidenceRequirements(long revision, List<EvidenceRequirement> requirements,
      boolean canAttach, boolean canWaive, WorkflowExecution.Status pendingDisposition,
      WorkflowExecution.Decision pendingDecision) {}

  @Transactional
  public EvidenceRequirements evidenceRequirements(Long jobId) {
    User actor = authorization.access(false);
    var job = jobs.find(jobId).orElseThrow(() -> new ForbiddenException("Job access denied"));
    authorization.authorizeOwner(actor, job);
    var result = readJob(job);
    var state = result.state();
    var outstanding = requirements.findOutstandingByJob(jobId).stream().map(item ->
        new EvidenceRequirement(item.getId(), item.getEvent().getId(), item.getContext(),
            item.getOccurrenceId() == null ? null : new WorkflowCursor(item.getOccurrenceId(), item.getRuleId()),
            item.getDisposition())).toList();
    boolean sameOrganization = Objects.equals(job.getOrganizationId(), actor.getOrganization().getId());
    boolean privileged = authorization.hasVerifiedRole(actor, "technician")
        || authorization.hasVerifiedRole(actor, "supervisor") || authorization.hasVerifiedRole(actor, "administrator");
    boolean open = !List.of(WorkflowLifecycle.COMPLETED, WorkflowLifecycle.SCRAPPED,
        WorkflowLifecycle.TERMINATED, WorkflowLifecycle.FAILED).contains(state.lifecycle());
    WorkflowExecution.Status disposition = null;
    WorkflowExecution.Decision decision = null;
    if (state.lifecycle() == WorkflowLifecycle.PENDING_EVIDENCE) {
      disposition = JobWorkflowPersistence.replay(new WorkflowRehydration(snapshot(state.snapshot())),
          result.history(), state).intendedDisposition();
      var pendingEvent = result.history().stream().filter(JobWorkflowPersistence.Event::outstandingDispositionEvidence)
          .reduce((first, second) -> second).orElseThrow();
      if (pendingEvent.review() != null) decision = pendingEvent.review().decision();
    }
    return new EvidenceRequirements(state.revision(), outstanding,
        open && sameOrganization && (privileged || Objects.equals(job.getOperatorId(), actor.getId())),
        open && sameOrganization && privileged, disposition, decision);
  }

  @Transactional
  public boolean available(Long deviceTypeId) {
    User actor = authorization.access(false);
    if (deviceTypeId == null || deviceTypeId <= 0) return false;
    try {
      return availabilityResolver.available(deviceTypeId, actor.getOrganization().getId());
    } catch (NotFoundException | IllegalArgumentException e) {
      return false;
    }
  }

  @Transactional
  public List<Job> list(int offset, int limit) {
    if (offset < 0 || limit < 1 || limit > 100) throw new IllegalArgumentException("Invalid pagination");
    User actor = authorization.access(false);
    Long organizationId = authorization.hasVerifiedRole(actor, "administrator")
        ? null : actor.getOrganization().getId();
    return jobs.workflowQueue(organizationId, offset, limit);
  }

  @Transactional
  public Result read(Long jobId) {
    return readJob(authorizedReadJob(jobId));
  }

  @Transactional
  public List<User> technicians(Long jobId) {
    var job = authorizedReadJob(jobId);
    var result = readJob(job);
    if (result.state().lifecycle() != WorkflowLifecycle.ESCALATED
        || result.escalationPriority() != WorkflowExecution.Priority.URGENT) return List.of();
    return users.findActiveTechnicians(job.getOrganizationId());
  }

  private Job authorizedReadJob(Long jobId) {
    User actor = authorization.access(false);
    var job = jobs.find(jobId)
        .orElseThrow(() -> new ForbiddenException("Job access denied"));
    authorization.authorizeOwner(actor, job);
    return job;
  }

  private Result readJob(Job job) {
    if (runtime.readState(job.getId(), job.getOrganizationId()).isEmpty())
      throw new jakarta.ws.rs.NotFoundException("Workflow not found");
    return result(job);
  }

  @Transactional(rollbackOn = Exception.class)
  public Result resolveEvidence(Long jobId, long revision, long requirementId, String token,
      UUID evidenceId, String reason) {
    User actor = authorization.access(reason != null);
    if (jobId == null || revision < 0 || requirementId <= 0 || token == null
        || !token.matches("[A-Za-z0-9._~-]{1,128}")
        || (evidenceId == null) == (reason == null) || (reason != null && reason.isBlank()))
      throw new JobWorkflowAnswerOrchestrator.Rejected("Invalid evidence resolution");
    var job = revisions.lock(jobId, actor.getOrganization().getId())
        .orElseThrow(() -> new ForbiddenException("Job access denied"));
    if (reason != null) authorization.authorizeMutation(actor, job);
    else authorization.authorizeEvidence(actor, job);
    var request = new WorkflowEvidenceResolutionRequestDao.Request(actor.getId(), requirementId, revision, evidenceId, reason);
    var existing = resolutionRequests.find(jobId, token);
    if (existing != null) {
      if (!existing.equals(request)) throw new StartConflict("Idempotency token already used with different resolution parameters");
      return result(job);
    }
    revisions.requireRevision(job, revision);
    var state = runtime.readState(jobId, job.getOrganizationId())
        .orElseThrow(() -> new IllegalStateException("Workflow not initialized"));
    if (List.of(WorkflowLifecycle.COMPLETED, WorkflowLifecycle.SCRAPPED, WorkflowLifecycle.TERMINATED,
        WorkflowLifecycle.FAILED).contains(state.lifecycle()))
      throw new JobWorkflowAnswerOrchestrator.Rejected("Job is closed");
    var requirement = requirements.findOutstandingByJob(jobId).stream()
        .filter(item -> item.getId() == requirementId).findFirst()
        .orElseThrow(() -> new JobWorkflowAnswerOrchestrator.Rejected("Outstanding requirement not found"));
    if (evidenceId != null) {
      var cursor = requirement.getOccurrenceId() == null ? null
          : new WorkflowCursor(requirement.getOccurrenceId(), requirement.getRuleId());
      evidence.associate(List.of(evidenceId), actor, jobId, null, requirement.getEvent().getId(),
          requirement.getContext(), cursor, requirement.getDisposition());
    } else {
      waivers.persist(new WorkflowEvidenceWaiver(requirement, actor, reason, OffsetDateTime.now()));
    }
    resolutionRequests.insert(jobId, token, request);
    var remaining = requirements.findOutstandingByJob(jobId);
    if (state.lifecycle() == WorkflowLifecycle.PENDING_EVIDENCE && remaining.stream()
        .noneMatch(item -> item.getContext() == EvidenceContext.DEFECT || item.getContext() == EvidenceContext.FINAL)) {
      var adapter = new WorkflowRehydration(snapshot(state.snapshot()));
      var previous = JobWorkflowPersistence.replay(adapter, runtime.readEvents(jobId, job.getOrganizationId()), state);
      var next = WorkflowExecution.resolveEvidence(previous, previous.cursor(), previous.intendedDisposition());
      runtime.resolveEvidence(jobId, job.getOrganizationId(), revision, state, next.status().name());
      sync(job, adapter, next);
    } else {
      runtime.recordEvidenceProgress(jobId, job.getOrganizationId(), revision);
    }
    jobs.flush();
    audit.appendHuman(job, actor, evidenceId == null ? "EVIDENCE_WAIVED" : "EVIDENCE_ATTACHED",
        write(new EvidenceResolution(requirementId, evidenceId, reason)));
    return result(job);
  }

  private record EvidenceResolution(long requirementId, UUID evidenceId, String reason) {}

  @Transactional(rollbackOn = Exception.class)
  public Result correctEvidence(Long jobId, long revision, UUID originalId, UUID currentId,
      UUID replacementId, String reason, String token) {
    User actor = authorization.access(false);
    if (jobId == null || revision < 0 || originalId == null || currentId == null || replacementId == null
        || reason == null || reason.isBlank() || token == null || !token.matches("[A-Za-z0-9._~-]{1,128}"))
      throw new JobWorkflowAnswerOrchestrator.Rejected("Invalid evidence correction");
    var job = revisions.lock(jobId, actor.getOrganization().getId())
        .orElseThrow(() -> new ForbiddenException("Job access denied"));
    authorization.authorizeEvidence(actor, job);
    var request = new WorkflowEvidenceCorrectionDao.Request(actor.getId(), revision, originalId, currentId, replacementId, reason);
    var existing = corrections.findRequest(jobId, token);
    if (existing != null) {
      if (!existing.equals(request)) throw new StartConflict("Idempotency token already used with different correction parameters");
      return result(job);
    }
    revisions.requireRevision(job, revision);
    var state = runtime.readState(jobId, job.getOrganizationId())
        .orElseThrow(() -> new IllegalStateException("Workflow not initialized"));
    if (List.of(WorkflowLifecycle.COMPLETED, WorkflowLifecycle.SCRAPPED, WorkflowLifecycle.TERMINATED,
        WorkflowLifecycle.FAILED).contains(state.lifecycle()))
      throw new JobWorkflowAnswerOrchestrator.Rejected("Job is closed");
    var original = corrections.findOriginal(jobId, originalId);
    if (original == null) throw new JobWorkflowAnswerOrchestrator.Rejected("Original evidence not found");
    var chain = corrections.findByOriginal(originalId);
    var previous = chain.isEmpty() ? null : chain.getLast();
    var current = previous == null ? original : previous.getReplacement();
    if (!current.getEvidence().getId().equals(currentId))
      throw new JobWorkflowAnswerOrchestrator.Rejected("Current evidence designation changed");
    var cursor = original.getOccurrenceId() == null ? null : new WorkflowCursor(original.getOccurrenceId(), original.getRuleId());
    evidence.associate(List.of(replacementId), actor, jobId, null, original.getEvent().getId(),
        original.getContext(), cursor, original.getDisposition());
    var replacement = corrections.findAssociation(replacementId);
    corrections.persist(new WorkflowEvidenceCorrection(original, previous, replacement, actor, reason, OffsetDateTime.now()));
    corrections.insertRequest(jobId, token, request);
    runtime.recordEvidenceProgress(jobId, job.getOrganizationId(), revision);
    jobs.flush();
    audit.appendHuman(job, actor, "EVIDENCE_CORRECTED", write(request));
    return result(job);
  }

  @Transactional(rollbackOn = Exception.class)
  public Result start(long deviceTypeId, String deviceIdentifier, String token) throws NotFoundException {
    return start(deviceTypeId, deviceIdentifier, token, Set.of());
  }

  @Transactional(rollbackOn = Exception.class)
  public Result start(long deviceTypeId, String deviceIdentifier, String token, Collection<UUID> evidenceIds) throws NotFoundException {
    User actor = authorization.access(false);
    if (evidenceIds != null && evidenceIds.stream().anyMatch(Objects::isNull))
      throw new JobWorkflowAnswerOrchestrator.Rejected("Invalid evidence identifiers");
    var intake = evidenceIds == null ? Set.<UUID>of() : Set.copyOf(evidenceIds);
    if (deviceTypeId <= 0 || deviceIdentifier == null || deviceIdentifier.isBlank()
        || token == null || !token.matches("[A-Za-z0-9._~-]{1,128}"))
      throw new IllegalArgumentException("Device type, identifier and valid idempotency token required");
    long jobId = jobs.allocateId();
    if (!startIdempotency.insert(actor.getOrganization().getId(), actor.getId(), token, deviceTypeId, deviceIdentifier, jobId)) {
      var existingStart = startIdempotency.find(actor.getOrganization().getId(), actor.getId(), token);
      if (existingStart.deviceTypeId() != deviceTypeId || !deviceIdentifier.equals(existingStart.deviceIdentifier()))
        throw new StartConflict("Idempotency token already used with different start parameters");
      var existing = jobs.lock(existingStart.jobId(), actor.getOrganization().getId())
          .orElseThrow(() -> new IllegalStateException("Idempotent workflow job missing"));
      authorization.authorizeAssigned(actor, existing);
      if (!evidence.intakeIds(existing.getId(), token).equals(intake))
        throw new StartConflict("Idempotency token already used with different evidence");
      return result(existing);
    }
    var type = deviceService.findDeviceType(deviceTypeId)
        .orElseThrow(() -> new NotFoundException("Device type not found"));
    var payload = resolver.resolveAndPersist(type, actor.getOrganization());
    var pinned = snapshot(payload.getPayload());
    var adapter = new WorkflowRehydration(pinned);
    var next = adapter.start();
    var device = devices.register(actor.getOrganization().getId(), deviceIdentifier, deviceTypeId);
    var job = new Job(jobId, actor.getOrganization(), device, actor,
        payload, JobStatus.valueOf(next.status().name()), OffsetDateTime.now());
    sync(job, adapter, next);
    jobs.save(job);
    if (runtime.readState(job.getId(), job.getOrganizationId()).isPresent()
        || !runtime.readEvents(job.getId(), job.getOrganizationId()).isEmpty()) {
      throw new IllegalStateException("Workflow already initialized");
    }
    runtime.write(job.getId(), job.getOrganizationId(), job.getVersion(), payload.getPayload(),
        WorkflowLifecycle.IN_PROGRESS, adapter.identity(next.cursor()), "START", List.of(), new WorkflowInvalidation(List.of()));
    long startEvent = runtime.readEvents(jobId, job.getOrganizationId()).getLast().id();
    if (pinned.intakePhotoRequired()) requirements.create(jobId, startEvent, EvidenceContext.INTAKE, null, null, null);
    if (!intake.isEmpty()) evidence.associate(intake, actor, jobId, token,
        startEvent, EvidenceContext.INTAKE, null, null);
    audit.appendHuman(job, actor, "WORKFLOW_STARTED", write(new Transition(null, next.status().name(), null, adapter.identity(next.cursor()), null)));
    return result(job);
  }

  public static class StartConflict extends RuntimeException {
    public StartConflict(String message) { super(message); }
  }

  Result answer(Long jobId, long revision, WorkflowCursor cursor, WorkflowOutcome.Answer answer) {
    return answerInternal(jobId, revision, cursor, answer, null);
  }

  @Transactional(rollbackOn = Exception.class)
  public Result answer(Long jobId, long revision, WorkflowCursor cursor, WorkflowOutcome.Answer answer,
      JobWorkflowAnswerOrchestrator.Attempt attempt) {
    return answer(jobId, revision, cursor, answer, attempt, Set.of(), Set.of());
  }

  @Transactional(rollbackOn = Exception.class)
  public Result answer(Long jobId, long revision, WorkflowCursor cursor, WorkflowOutcome.Answer answer,
      JobWorkflowAnswerOrchestrator.Attempt attempt, Collection<UUID> defect, Collection<UUID> finals) {
    Objects.requireNonNull(attempt, "Orchestrator attempt required");
    return answerInternal(jobId, revision, cursor, answer, attempt, defect, finals);
  }

  private Result answerInternal(Long jobId, long revision, WorkflowCursor cursor, WorkflowOutcome.Answer answer,
      JobWorkflowAnswerOrchestrator.Attempt attempt) {
    return answerInternal(jobId, revision, cursor, answer, attempt, Set.of(), Set.of());
  }

  private Result answerInternal(Long jobId, long revision, WorkflowCursor cursor, WorkflowOutcome.Answer answer,
      JobWorkflowAnswerOrchestrator.Attempt attempt, Collection<UUID> defect, Collection<UUID> finals) {
    var calculation = calculateAnswer(jobId, revision, cursor, answer, attempt);
    var actor = calculation.actor();
    var job = calculation.job();
    var state = calculation.state();
    var adapter = calculation.adapter();
    var previous = calculation.previous();
    var next = calculation.next();
    var pinned = snapshot(state.snapshot());
    var position = adapter.position(cursor);
    var rule = pinned.sections().get(position.section()).rules().get(position.rule());
    boolean requiredDefect = rule.type() == nl.saxion.e6.recondition.domain.RuleType.INSPECTION_POINT
        && rule.photoRequired() && answer == WorkflowOutcome.Answer.FAIL;
    boolean hasDefect = defect != null && !defect.isEmpty();
    if (requiredDefect && !hasDefect)
      throw new JobWorkflowAnswerOrchestrator.Rejected("Required defect photo missing");
    var disposition = next.status();
    boolean finalDecision = disposition == WorkflowExecution.Status.COMPLETED || disposition == WorkflowExecution.Status.SCRAPPED;
    boolean pending = finalDecision && ((pinned.finalPhotoRequired() && (finals == null || finals.isEmpty()))
        || requirements.findOutstandingByJob(jobId).stream().anyMatch(r -> r.getContext() == EvidenceContext.DEFECT));
    if (pending) next = WorkflowExecution.answer(previous, position,
        WorkflowExecution.Outcome.valueOf(answer.name()), true);
    if (finals != null && !finals.isEmpty() && !finalDecision)
      throw new JobWorkflowAnswerOrchestrator.Rejected("No final disposition produced");
    runtime.write(jobId, job.getOrganizationId(), revision, state.snapshot(), WorkflowLifecycle.valueOf(next.status().name()),
        adapter.identity(next.cursor()), "ANSWER", List.of(new WorkflowOutcome(cursor, answer)), new WorkflowInvalidation(List.of()));
    if (requiredDefect || (finalDecision && pinned.finalPhotoRequired()) || hasDefect || (finals != null && !finals.isEmpty())) {
      long eventId = runtime.readEvents(jobId, job.getOrganizationId()).getLast().id();
      if (requiredDefect) requirements.create(jobId, eventId, EvidenceContext.DEFECT, cursor.occurrenceId(), cursor.ruleId(), null);
      if (finalDecision && pinned.finalPhotoRequired()) requirements.create(jobId, eventId, EvidenceContext.FINAL, null, null, disposition.name());
      evidence.associate(defect, actor, jobId, null, eventId, EvidenceContext.DEFECT, cursor, null);
      evidence.associate(finals, actor, jobId, null, eventId, EvidenceContext.FINAL, null, disposition.name());
    }
    sync(job, adapter, next);
    jobs.flush();
    audit.appendHuman(job, actor, "WORKFLOW_ANSWERED", write(new Transition(previous.status().name(), next.status().name(),
        cursor, adapter.identity(next.cursor()), next.priority() == null ? null : next.priority().name())));
    return result(job);
  }

  public record AnswerPreview(long revision, WorkflowExecution.Status disposition) {}

  @Transactional(rollbackOn = Exception.class)
  public AnswerPreview previewAnswer(Long jobId, long revision, WorkflowCursor cursor, WorkflowOutcome.Answer answer) {
    var next = calculateAnswer(jobId, revision, cursor, answer, null).next();
    var disposition = List.of(WorkflowExecution.Status.COMPLETED, WorkflowExecution.Status.SCRAPPED).contains(next.status())
        ? next.status() : null;
    return new AnswerPreview(revision, disposition);
  }

  private record AnswerCalculation(User actor, Job job, JobWorkflowPersistence.State state,
      WorkflowRehydration adapter, WorkflowExecution.State previous, WorkflowExecution.State next) {}

  private AnswerCalculation calculateAnswer(Long jobId, long revision, WorkflowCursor cursor, WorkflowOutcome.Answer answer,
      JobWorkflowAnswerOrchestrator.Attempt attempt) {
    if (jobId == null || revision < 0 || cursor == null || answer == null)
      throw new JobWorkflowAnswerOrchestrator.Rejected("Job, non-negative revision, cursor and answer required");
    User actor = authorization.access(false);
    var job = revisions.lock(Objects.requireNonNull(jobId), actor.getOrganization().getId())
        .orElseThrow(() -> new ForbiddenException("Job access denied"));
    authorization.authorizeAssigned(actor, job);
    revisions.requireRevision(job, revision);
    if (attempt != null) attempt.authorized(job.getOrganizationId(), actor.getIssuer(), actor.getSubject());
    var state = runtime.readState(jobId, job.getOrganizationId()).orElseThrow(() -> new IllegalStateException("Workflow not initialized"));
    if (state.lifecycle() != WorkflowLifecycle.IN_PROGRESS)
      throw new JobWorkflowAnswerOrchestrator.Rejected("Job is not in progress");
    var payload = payloads.find(job.getConfigurationPayloadId()).orElseThrow(() -> new IllegalStateException("Pinned snapshot missing"));
    if (!WorkflowSnapshotResolver.SNAPSHOT_SCHEMA.equals(payload.getSchemaVersion())
        || !state.snapshot().equals(payload.getPayload())) throw new IllegalStateException("Pinned snapshot mismatch");
    var events = runtime.readEvents(jobId, job.getOrganizationId());
    var pinned = snapshot(state.snapshot());
    var adapter = new WorkflowRehydration(pinned);
    var previous = JobWorkflowPersistence.replay(adapter, events, state);
    if (!job.getStatus().name().equals(state.lifecycle().name()) || !Objects.equals(job.getCursor(), write(state.cursor())))
      throw new IllegalStateException("Inconsistent job state");
    if (!Objects.equals(cursor, state.cursor())) throw new JobWorkflowAnswerOrchestrator.Rejected("Not the current rule");
    var next = WorkflowExecution.answer(previous, adapter.position(cursor),
        WorkflowExecution.Outcome.valueOf(Objects.requireNonNull(answer).name()), false);
    var position = adapter.position(cursor);
    boolean safetyEscalation = pinned.sections().get(position.section()).rules().get(position.rule()).type()
        == nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE && next.status() == WorkflowExecution.Status.ESCALATED;
    if (!safetyEscalation && requirements.findOutstandingByJob(jobId).stream()
        .anyMatch(r -> r.getContext() == EvidenceContext.INTAKE))
      throw new JobWorkflowAnswerOrchestrator.Rejected("Required intake photo missing");
    return new AnswerCalculation(actor, job, state, adapter, previous, next);
  }

  @Transactional(rollbackOn = Exception.class)
  public Result command(Long jobId, long revision, WorkflowCursor cursor, WorkflowExecution.Command command,
      JobWorkflowAnswerOrchestrator.Attempt attempt) {
    Objects.requireNonNull(attempt, "Orchestrator attempt required");
    if (jobId == null || revision < 0 || cursor == null || command == null)
      throw new JobWorkflowAnswerOrchestrator.Rejected("Job, non-negative revision, cursor and command required");
    User actor = authorization.access(command == WorkflowExecution.Command.UNDO);
    var job = revisions.lock(jobId, actor.getOrganization().getId())
        .orElseThrow(() -> new ForbiddenException("Job access denied"));
    if (command == WorkflowExecution.Command.HOLD) authorization.authorizeHold(actor, job);
    else if (command == WorkflowExecution.Command.RESUME || command == WorkflowExecution.Command.UNDO) authorization.authorizeMutation(actor, job);
    else authorization.authorizeAssigned(actor, job);
    revisions.requireRevision(job, revision);
    attempt.authorized(job.getOrganizationId(), actor.getIssuer(), actor.getSubject());
    var state = runtime.readState(jobId, job.getOrganizationId()).orElseThrow(() -> new IllegalStateException("Workflow not initialized"));
    boolean eligible = command == WorkflowExecution.Command.UNDO
        ? List.of(WorkflowLifecycle.COMPLETED, WorkflowLifecycle.SCRAPPED).contains(state.lifecycle())
        : command == WorkflowExecution.Command.RESUME
            ? List.of(WorkflowLifecycle.ON_HOLD, WorkflowLifecycle.REPAIRED).contains(state.lifecycle())
            : state.lifecycle() == WorkflowLifecycle.IN_PROGRESS;
    if (!eligible)
      throw new JobWorkflowAnswerOrchestrator.Rejected("Invalid lifecycle for command");
    var payload = payloads.find(job.getConfigurationPayloadId()).orElseThrow(() -> new IllegalStateException("Pinned snapshot missing"));
    if (!WorkflowSnapshotResolver.SNAPSHOT_SCHEMA.equals(payload.getSchemaVersion())
        || !state.snapshot().equals(payload.getPayload())) throw new IllegalStateException("Pinned snapshot mismatch");
    var pinned = snapshot(state.snapshot());
    var adapter = new WorkflowRehydration(pinned);
    var previous = JobWorkflowPersistence.replay(adapter, runtime.readEvents(jobId, job.getOrganizationId()), state);
    if (!job.getStatus().name().equals(state.lifecycle().name()) || !Objects.equals(job.getCursor(), write(state.cursor())))
      throw new IllegalStateException("Inconsistent job state");
    if (!Objects.equals(cursor, state.cursor())) throw new JobWorkflowAnswerOrchestrator.Rejected("Not the current rule");
    WorkflowExecution.State next;
    try {
      next = WorkflowExecution.command(previous, adapter.position(cursor), command);
    } catch (IllegalStateException e) {
      if (command == WorkflowExecution.Command.GO_BACK || command == WorkflowExecution.Command.UNDO)
        throw new JobWorkflowAnswerOrchestrator.Rejected(e.getMessage());
      throw e;
    }
    var invalidated = new java.util.ArrayList<WorkflowCursor>();
    if (command == WorkflowExecution.Command.RESUME
        && pinned.sections().get(previous.cursor().section()).phase() == nl.saxion.e6.recondition.domain.WorkflowPhaseType.SAFETY_CHECK) {
      for (int s = previous.cursor().section(); s < previous.outcomes().size(); s++) {
        for (int r = 0; r < previous.outcomes().get(s).size(); r++)
          invalidated.add(adapter.identity(new WorkflowExecution.Cursor(s, r)));
      }
    } else if (command == WorkflowExecution.Command.UNDO) {
      if (previous.outcomes().get(previous.cursor().section()).size() > previous.cursor().rule()) invalidated.add(cursor);
    } else if (command == WorkflowExecution.Command.GO_BACK) {
      for (int s = next.cursor().section(); s < previous.outcomes().size(); s++) {
        int first = s == next.cursor().section() ? next.cursor().rule() : 0;
        for (int r = first; r < previous.outcomes().get(s).size(); r++)
          invalidated.add(adapter.identity(new WorkflowExecution.Cursor(s, r)));
      }
    }
    var nextCursor = adapter.identity(next.cursor());
    runtime.write(jobId, job.getOrganizationId(), revision, state.snapshot(), WorkflowLifecycle.valueOf(next.status().name()),
        nextCursor, command.name(), List.of(), new WorkflowInvalidation(invalidated));
    if (command == WorkflowExecution.Command.RESUME) job.setOperator(actor);
    sync(job, adapter, next);
    jobs.flush();
    audit.appendHuman(job, actor, "WORKFLOW_" + command.name(), write(new Transition(previous.status().name(),
        next.status().name(), cursor, nextCursor, next.priority() == null ? null : next.priority().name())));
    return result(job);
  }

  @Transactional(rollbackOn = Exception.class)
  public Result terminate(Long jobId, long revision, WorkflowCursor cursor, String justification,
      JobWorkflowAnswerOrchestrator.Attempt attempt) {
    Objects.requireNonNull(attempt, "Orchestrator attempt required");
    if (jobId == null || revision < 0 || cursor == null || justification == null || justification.isBlank())
      throw new JobWorkflowAnswerOrchestrator.Rejected("Job, non-negative revision, cursor and justification required");
    User actor = authorization.access(false);
    var job = revisions.lock(jobId, actor.getOrganization().getId())
        .orElseThrow(() -> new ForbiddenException("Job access denied"));
    authorization.authorizeMutation(actor, job);
    revisions.requireRevision(job, revision);
    attempt.authorized(job.getOrganizationId(), actor.getIssuer(), actor.getSubject());
    var state = runtime.readState(jobId, job.getOrganizationId()).orElseThrow(() -> new IllegalStateException("Workflow not initialized"));
    if (List.of(WorkflowLifecycle.COMPLETED, WorkflowLifecycle.SCRAPPED, WorkflowLifecycle.TERMINATED,
        WorkflowLifecycle.FAILED).contains(state.lifecycle()))
      throw new JobWorkflowAnswerOrchestrator.Rejected("Invalid lifecycle for termination");
    boolean privileged = authorization.hasVerifiedRole(actor, "technician") || authorization.hasVerifiedRole(actor, "supervisor")
        || authorization.hasVerifiedRole(actor, "administrator");
    if (!privileged && state.lifecycle() != WorkflowLifecycle.ON_HOLD && state.lifecycle() != WorkflowLifecycle.REPAIRED) {
      if (state.lifecycle() != WorkflowLifecycle.IN_PROGRESS) throw new ForbiddenException("Technician required");
      authorization.authorizeAssigned(actor, job);
    }
    var payload = payloads.find(job.getConfigurationPayloadId()).orElseThrow(() -> new IllegalStateException("Pinned snapshot missing"));
    if (!WorkflowSnapshotResolver.SNAPSHOT_SCHEMA.equals(payload.getSchemaVersion())
        || !state.snapshot().equals(payload.getPayload())) throw new IllegalStateException("Pinned snapshot mismatch");
    var adapter = new WorkflowRehydration(snapshot(state.snapshot()));
    var previous = JobWorkflowPersistence.replay(adapter, runtime.readEvents(jobId, job.getOrganizationId()), state);
    if (!job.getStatus().name().equals(state.lifecycle().name()) || !Objects.equals(job.getCursor(), write(state.cursor())))
      throw new IllegalStateException("Inconsistent job state");
    if (!Objects.equals(cursor, state.cursor())) throw new JobWorkflowAnswerOrchestrator.Rejected("Not the current rule");
    WorkflowExecution.State next;
    try {
      next = WorkflowExecution.terminate(previous, adapter.position(cursor), justification);
    } catch (IllegalStateException | IllegalArgumentException e) {
      throw new JobWorkflowAnswerOrchestrator.Rejected(e.getMessage());
    }
    var termination = new JobWorkflowPersistence.Termination(cursor, actor.getIssuer(), actor.getSubject(), justification);
    runtime.writeTermination(jobId, job.getOrganizationId(), revision, state.snapshot(), WorkflowLifecycle.TERMINATED,
        cursor, termination);
    sync(job, adapter, next);
    jobs.flush();
    audit.appendHuman(job, actor, "WORKFLOW_TERMINATED", write(termination));
    return result(job);
  }

  @Transactional(rollbackOn = Exception.class)
  public Result review(Long jobId, long revision, WorkflowExecution.Decision decision, String justification,
      JobWorkflowAnswerOrchestrator.Attempt attempt) {
    return review(jobId, revision, decision, justification, attempt, Set.of());
  }

  @Transactional(rollbackOn = Exception.class)
  public Result review(Long jobId, long revision, WorkflowExecution.Decision decision, String justification,
      JobWorkflowAnswerOrchestrator.Attempt attempt, Collection<UUID> finals) {
    Objects.requireNonNull(attempt, "Orchestrator attempt required");
    if (jobId == null || revision < 0 || decision == null || justification == null || justification.isBlank())
      throw new JobWorkflowAnswerOrchestrator.Rejected("Job, non-negative revision, decision and justification required");
    User actor = authorization.access(true);
    var job = revisions.lock(jobId, actor.getOrganization().getId())
        .orElseThrow(() -> new ForbiddenException("Job access denied"));
    authorization.authorizeMutation(actor, job);
    revisions.requireRevision(job, revision);
    attempt.authorized(job.getOrganizationId(), actor.getIssuer(), actor.getSubject());
    var state = runtime.readState(jobId, job.getOrganizationId()).orElseThrow(() -> new IllegalStateException("Workflow not initialized"));
    if (state.lifecycle() != WorkflowLifecycle.ESCALATED)
      throw new JobWorkflowAnswerOrchestrator.Rejected("Job is not escalated");
    var payload = payloads.find(job.getConfigurationPayloadId()).orElseThrow(() -> new IllegalStateException("Pinned snapshot missing"));
    if (!WorkflowSnapshotResolver.SNAPSHOT_SCHEMA.equals(payload.getSchemaVersion())
        || !state.snapshot().equals(payload.getPayload())) throw new IllegalStateException("Pinned snapshot mismatch");
    var pinned = snapshot(state.snapshot());
    var adapter = new WorkflowRehydration(pinned);
    var previous = JobWorkflowPersistence.replay(adapter, runtime.readEvents(jobId, job.getOrganizationId()), state);
    if (!job.getStatus().name().equals(state.lifecycle().name()) || !Objects.equals(job.getCursor(), write(state.cursor()))
        || !Objects.equals(job.getEscalationContext(), previous.priority().name()))
      throw new IllegalStateException("Inconsistent job state");
    var active = previous.outcomes().get(previous.cursor().section());
    var invalidated = new java.util.ArrayList<WorkflowCursor>();
    if (decision == WorkflowExecution.Decision.RESUME) {
      if (previous.escalationCause() == WorkflowExecution.EscalationCause.SECTION_SCORE) {
        int firstScoredRule = -1;
        var rules = pinned.sections().get(previous.cursor().section()).rules();
        for (int i = 0; i < rules.size(); i++) {
          if (rules.get(i).type() != nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE
              && rules.get(i).weight() != null && rules.get(i).weight().signum() > 0) {
            firstScoredRule = i;
            break;
          }
        }
        if (firstScoredRule >= 0) {
          for (int r = firstScoredRule; r < active.size(); r++) {
            invalidated.add(adapter.identity(new WorkflowExecution.Cursor(previous.cursor().section(), r)));
          }
        }
      } else if (active.size() > previous.cursor().rule()) {
        invalidated.add(state.cursor());
      }
    }
    var invalidation = new WorkflowInvalidation(invalidated);
    var next = WorkflowExecution.review(previous, previous.cursor(), decision, justification);
    boolean scrap = decision == WorkflowExecution.Decision.SCRAP_DEVICE;
    boolean pending = scrap && ((pinned.finalPhotoRequired() && (finals == null || finals.isEmpty()))
        || requirements.findOutstandingByJob(jobId).stream().anyMatch(r -> r.getContext() == EvidenceContext.DEFECT));
    if (pending) next = WorkflowExecution.review(previous, previous.cursor(), decision, justification, true);
    if (finals != null && !finals.isEmpty() && !List.of(WorkflowExecution.Status.SCRAPPED, WorkflowExecution.Status.TERMINATED).contains(next.status()))
      if (!pending) throw new JobWorkflowAnswerOrchestrator.Rejected("No final disposition produced");
    var review = new JobWorkflowPersistence.Review(state.cursor(), decision, previous.priority(),
        actor.getIssuer(), actor.getSubject(), justification);
    runtime.write(jobId, job.getOrganizationId(), revision, state.snapshot(), WorkflowLifecycle.valueOf(next.status().name()),
        adapter.identity(next.cursor()), "REVIEW", List.of(), invalidation, review);
    if ((scrap && pinned.finalPhotoRequired()) || (finals != null && !finals.isEmpty())) {
      long eventId = runtime.readEvents(jobId, job.getOrganizationId()).getLast().id();
      if (scrap && pinned.finalPhotoRequired()) requirements.create(jobId, eventId, EvidenceContext.FINAL, null, null, "SCRAPPED");
      evidence.associate(finals, actor, jobId, null, eventId, EvidenceContext.FINAL, null, scrap ? "SCRAPPED" : next.status().name());
    }
    sync(job, adapter, next);
    jobs.flush();
    audit.appendHuman(job, actor, "WORKFLOW_REVIEWED", write(review));
    return result(job);
  }

  @Transactional(rollbackOn = Exception.class)
  public Result repairDecision(Long jobId, long revision, WorkflowExecution.RepairDecision decision, String justification,
      JobWorkflowAnswerOrchestrator.Attempt attempt, Collection<UUID> finals) {
    Objects.requireNonNull(attempt, "Orchestrator attempt required");
    if (jobId == null || revision < 0 || decision == null || justification == null || justification.isBlank()
        || (finals != null && finals.stream().anyMatch(Objects::isNull)))
      throw new JobWorkflowAnswerOrchestrator.Rejected("Job, non-negative revision, decision and justification required");
    User actor = authorization.access(true);
    var job = revisions.lock(jobId, actor.getOrganization().getId())
        .orElseThrow(() -> new ForbiddenException("Job access denied"));
    authorization.authorizeMutation(actor, job);
    revisions.requireRevision(job, revision);
    attempt.authorized(job.getOrganizationId(), actor.getIssuer(), actor.getSubject());
    var state = runtime.readState(jobId, job.getOrganizationId()).orElseThrow(() -> new IllegalStateException("Workflow not initialized"));
    if (state.lifecycle() != WorkflowLifecycle.IN_REPAIR)
      throw new JobWorkflowAnswerOrchestrator.Rejected("Job is not in repair");
    var payload = payloads.find(job.getConfigurationPayloadId()).orElseThrow(() -> new IllegalStateException("Pinned snapshot missing"));
    if (!WorkflowSnapshotResolver.SNAPSHOT_SCHEMA.equals(payload.getSchemaVersion())
        || !state.snapshot().equals(payload.getPayload())) throw new IllegalStateException("Pinned snapshot mismatch");
    var pinned = snapshot(state.snapshot());
    var adapter = new WorkflowRehydration(pinned);
    var previous = JobWorkflowPersistence.replay(adapter, runtime.readEvents(jobId, job.getOrganizationId()), state);
    if (!job.getStatus().name().equals(state.lifecycle().name()) || !Objects.equals(job.getCursor(), write(state.cursor())))
      throw new IllegalStateException("Inconsistent job state");
    boolean scrap = decision == WorkflowExecution.RepairDecision.SCRAP_DEVICE;
    if (!scrap && finals != null && !finals.isEmpty())
      throw new JobWorkflowAnswerOrchestrator.Rejected("No final disposition produced");
    boolean pending = scrap && ((pinned.finalPhotoRequired() && (finals == null || finals.isEmpty()))
        || requirements.findOutstandingByJob(jobId).stream().anyMatch(r -> r.getContext() == EvidenceContext.DEFECT));
    var next = WorkflowExecution.repairDecision(previous, previous.cursor(), decision, justification, pending);
    var invalidated = new java.util.ArrayList<WorkflowCursor>();
    if (decision == WorkflowExecution.RepairDecision.REPAIR_DONE) {
      for (int s = 0; s < previous.outcomes().size(); s++)
        for (int r = 0; r < previous.outcomes().get(s).size(); r++)
          invalidated.add(adapter.identity(new WorkflowExecution.Cursor(s, r)));
    } else if (decision == WorkflowExecution.RepairDecision.HOLD
        && previous.outcomes().get(previous.cursor().section()).size() > previous.cursor().rule()) {
      invalidated.add(state.cursor());
    }
    var repair = new JobWorkflowPersistence.RepairDecision(state.cursor(), decision, actor.getIssuer(), actor.getSubject(), justification);
    runtime.writeRepairDecision(jobId, job.getOrganizationId(), revision, state.snapshot(),
        WorkflowLifecycle.valueOf(next.status().name()), adapter.identity(next.cursor()), new WorkflowInvalidation(invalidated), repair);
    if ((scrap && pinned.finalPhotoRequired()) || (finals != null && !finals.isEmpty())) {
      long eventId = runtime.readEvents(jobId, job.getOrganizationId()).getLast().id();
      if (pinned.finalPhotoRequired()) requirements.create(jobId, eventId, EvidenceContext.FINAL, null, null, "SCRAPPED");
      evidence.associate(finals, actor, jobId, null, eventId, EvidenceContext.FINAL, null, "SCRAPPED");
    }
    sync(job, adapter, next);
    jobs.flush();
    audit.appendHuman(job, actor, "WORKFLOW_REPAIR_DECIDED", write(repair));
    return result(job);
  }

  private void sync(Job job, WorkflowRehydration adapter, WorkflowExecution.State state) {
    job.setStatus(JobStatus.valueOf(state.status().name()));
    job.setCursor(write(adapter.identity(state.cursor())));
    job.setEscalationContext(state.priority() == null ? null : state.priority().name());
  }

  private Result result(Job job) {
    var state = runtime.readState(job.getId(), job.getOrganizationId()).orElseThrow();
    var events = runtime.readEvents(job.getId(), job.getOrganizationId());
    var pinned = snapshot(state.snapshot());
    WorkflowExecution.Priority priority = null;
    WorkflowExecution.Priority safetyPriority = null;
    if (state.lifecycle() == WorkflowLifecycle.ESCALATED) {
      var adapter = new WorkflowRehydration(pinned);
      var replay = JobWorkflowPersistence.replay(adapter, events, state);
      priority = replay.priority();
      var position = adapter.position(state.cursor());
      var lastWorkflowEvent = events.stream().filter(event -> !event.type().equals("EVIDENCE_PROGRESS"))
          .reduce((first, second) -> second).orElseThrow();
      if (lastWorkflowEvent.type().equals("ANSWER") && pinned.sections().get(position.section()).rules().get(position.rule()).type()
          == nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE) safetyPriority = priority;
    }
    String handlingInstructions = null;
    var failedRules = new java.util.HashSet<WorkflowCursor>();
    for (var event : events) {
      for (var outcome : event.outcomes()) {
        if (outcome.answer() == WorkflowOutcome.Answer.FAIL) {
          failedRules.add(outcome.cursor());
        } else {
          failedRules.remove(outcome.cursor());
        }
      }
      if (event.invalidation() != null) {
        failedRules.removeAll(event.invalidation().rules());
      }
    }
    for (var cursor : failedRules) {
      for (var section : pinned.sections()) {
        if (section.occurrenceId().equals(cursor.occurrenceId())) {
          for (var rule : section.rules()) {
            if (rule.ruleId().equals(cursor.ruleId())
                && rule.type() == nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE
                && rule.handlingInstructions() != null && !rule.handlingInstructions().isBlank()) {
              handlingInstructions = rule.handlingInstructions();
            }
          }
        }
      }
    }
    var instruction = state.lifecycle() == WorkflowLifecycle.REPAIRED
        ? "Repair is complete. Select RESUME to restart the workflow from the beginning."
        : pinned.statusInstructions().get(state.lifecycle().name());
    return new Result(job.getId(), job.getConfigurationPayloadId(), state, events, safetyPriority, priority,
        instruction == null || instruction.isBlank() ? null : instruction, handlingInstructions);
  }

  private WorkflowSnapshot snapshot(String value) {
    try { return json.readValue(value, WorkflowSnapshot.class); }
    catch (JsonProcessingException e) { throw new IllegalStateException("Invalid workflow snapshot", e); }
  }

  private String write(Object value) {
    try { return json.writeValueAsString(value); }
    catch (JsonProcessingException e) { throw new IllegalStateException("Cannot serialize workflow state", e); }
  }

  private record Transition(String previous, String next, WorkflowCursor from, WorkflowCursor to, String priority) {}
}