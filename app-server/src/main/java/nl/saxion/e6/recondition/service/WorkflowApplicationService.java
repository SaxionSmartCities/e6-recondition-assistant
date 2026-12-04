package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.ForbiddenException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.User;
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
import nl.saxion.e6.recondition.repository.UserDao;
import nl.saxion.e6.recondition.security.KeycloakJwtUserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;

/** Transactional application boundary for the evidence-free linear workflow. */
@ApplicationScoped
public class WorkflowApplicationService {
  @Inject SecurityIdentity identity;
  @Inject KeycloakJwtUserMapper tokenMapper;
  @Inject UserDao users;
  @Inject DeviceService deviceService;
  @Inject DeviceDao devices;
  @Inject JobDao jobs;
  @Inject WorkflowSnapshotResolver resolver;
  @Inject WorkflowAvailabilityResolver availabilityResolver;
  @Inject WorkflowRuntimePersistence runtime;
  @Inject ConfigurationPayloadDao payloads;
  @Inject EntityManager em;
  @Inject JobAuditService audit;
  @Inject ObjectMapper json;

  public record Result(UUID jobId, WorkflowRuntimePersistence.State state,
      List<WorkflowRuntimePersistence.Event> history, WorkflowExecution.Priority safetyEscalationPriority) {}

  @Transactional
  public boolean available(Long deviceTypeId) {
    User actor = actor();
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
    User actor = actor();
    return jobs.workflowQueue(actor.getOrganization().getId(), actor.getId(), offset, limit);
  }

  @Transactional
  public Result read(UUID jobId) {
    User actor = actor();
    var job = jobs.lock(jobId, actor.getOrganization().getId())
        .orElseThrow(() -> new ForbiddenException("Job access denied"));
    if (job.getOperatorId() != actor.getId()) throw new ForbiddenException("Assigned operator required");
    if (runtime.readState(jobId, job.getOrganizationId()).isEmpty())
      throw new jakarta.ws.rs.NotFoundException("Workflow not found");
    return result(job);
  }

  @Transactional(rollbackOn = Exception.class)
  public Result start(long deviceTypeId, String deviceIdentifier, String token) throws NotFoundException {
    User actor = actor();
    if (deviceTypeId <= 0 || deviceIdentifier == null || deviceIdentifier.isBlank()
        || token == null || !token.matches("[A-Za-z0-9._~-]{1,128}"))
      throw new IllegalArgumentException("Device type, identifier and valid idempotency token required");
    UUID jobId = UUID.randomUUID();
    int inserted = em.createNativeQuery("insert into workflow_start_idempotency (organization_id, actor_id, token, device_type_id, device_identifier, job_id) values (:org, :actor, :token, :type, :identifier, :job) on conflict (organization_id, actor_id, token) do nothing")
        .setParameter("org", actor.getOrganization().getId()).setParameter("actor", actor.getId())
        .setParameter("token", token).setParameter("type", deviceTypeId)
        .setParameter("identifier", deviceIdentifier).setParameter("job", jobId).executeUpdate();
    if (inserted == 0) {
      Object[] row = (Object[]) em.createNativeQuery("select device_type_id, device_identifier, job_id from workflow_start_idempotency where organization_id = :org and actor_id = :actor and token = :token")
          .setParameter("org", actor.getOrganization().getId()).setParameter("actor", actor.getId())
          .setParameter("token", token).getSingleResult();
      if (((Number) row[0]).longValue() != deviceTypeId || !deviceIdentifier.equals(row[1]))
        throw new StartConflict("Idempotency token already used with different start parameters");
      var existing = jobs.lock((UUID) row[2], actor.getOrganization().getId())
          .orElseThrow(() -> new IllegalStateException("Idempotent workflow job missing"));
      if (existing.getOperatorId() != actor.getId()) throw new ForbiddenException("Assigned operator required");
      return result(existing);
    }
    var type = deviceService.findDeviceType(deviceTypeId)
        .orElseThrow(() -> new NotFoundException("Device type not found"));
    var payload = resolver.resolveAndPersist(type, actor.getOrganization());
    var adapter = new WorkflowRehydration(snapshot(payload.getPayload()));
    var next = adapter.start();
    var device = devices.register(actor.getOrganization().getId(), deviceIdentifier, deviceTypeId);
    var job = new Job(jobId, actor.getOrganization().getId(), device.getId(), actor.getId(),
        payload.getId(), next.status().name(), OffsetDateTime.now());
    sync(job, adapter, next);
    jobs.save(job);
    if (runtime.readState(job.getId(), job.getOrganizationId()).isPresent()
        || !runtime.readEvents(job.getId(), job.getOrganizationId()).isEmpty()) {
      throw new IllegalStateException("Workflow already initialized");
    }
    runtime.write(job.getId(), job.getOrganizationId(), job.getVersion(), payload.getPayload(),
        WorkflowLifecycle.IN_PROGRESS, adapter.identity(next.cursor()), "START", List.of(), new WorkflowInvalidation(List.of()));
    audit.appendHuman(job, actor, "WORKFLOW_STARTED", write(new Transition(null, next.status().name(), null, adapter.identity(next.cursor()), null)));
    return result(job);
  }

  public static class StartConflict extends RuntimeException {
    public StartConflict(String message) { super(message); }
  }

  Result answer(UUID jobId, long revision, WorkflowCursor cursor, WorkflowOutcome.Answer answer) {
    return answerInternal(jobId, revision, cursor, answer, null);
  }

  @Transactional(rollbackOn = Exception.class)
  public Result answer(UUID jobId, long revision, WorkflowCursor cursor, WorkflowOutcome.Answer answer,
      WorkflowAnswerOrchestrator.Attempt attempt) {
    Objects.requireNonNull(attempt, "Orchestrator attempt required");
    return answerInternal(jobId, revision, cursor, answer, attempt);
  }

  private Result answerInternal(UUID jobId, long revision, WorkflowCursor cursor, WorkflowOutcome.Answer answer,
      WorkflowAnswerOrchestrator.Attempt attempt) {
    if (jobId == null || revision < 0 || cursor == null || answer == null)
      throw new WorkflowAnswerOrchestrator.Rejected("Job, non-negative revision, cursor and answer required");
    User actor = actor();
    var job = jobs.lock(Objects.requireNonNull(jobId), actor.getOrganization().getId())
        .orElseThrow(() -> new ForbiddenException("Job access denied"));
    if (job.getOperatorId() != actor.getId()) throw new ForbiddenException("Assigned operator required");
    if (job.getVersion() != revision) throw new OptimisticLockException("Stale job revision");
    if (cursor == null || answer == null) throw new WorkflowAnswerOrchestrator.Rejected("Answer and cursor required");
    if (attempt != null) attempt.authorized(job.getOrganizationId(), actor.getIssuer(), actor.getSubject());
    var state = runtime.readState(jobId, job.getOrganizationId()).orElseThrow(() -> new IllegalStateException("Workflow not initialized"));
    if (state.lifecycle() != WorkflowLifecycle.IN_PROGRESS)
      throw new WorkflowAnswerOrchestrator.Rejected("Job is not in progress");
    var payload = payloads.find(job.getConfigurationPayloadId()).orElseThrow(() -> new IllegalStateException("Pinned snapshot missing"));
    if (!WorkflowSnapshotResolver.SNAPSHOT_SCHEMA.equals(payload.getSchemaVersion())
        || !state.snapshot().equals(payload.getPayload())) throw new IllegalStateException("Pinned snapshot mismatch");
    var events = runtime.readEvents(jobId, job.getOrganizationId());
    if (events.isEmpty() || !events.getFirst().type().equals("START")
        || !events.getFirst().outcomes().isEmpty() || !events.getFirst().invalidation().rules().isEmpty()
        || events.stream().skip(1).anyMatch(e -> !e.type().equals("ANSWER") || e.outcomes().size() != 1
            || !e.invalidation().rules().isEmpty())) throw new IllegalStateException("Inconsistent workflow history");
    var adapter = new WorkflowRehydration(snapshot(state.snapshot()));
    var previous = adapter.rehydrate(events.stream().flatMap(e -> e.outcomes().stream()).toList(),
        events.stream().map(WorkflowRuntimePersistence.Event::invalidation).toList(), state.lifecycle(), state.cursor());
    if (!job.getStatus().equals(state.lifecycle().name()) || !Objects.equals(job.getCursor(), write(state.cursor())))
      throw new IllegalStateException("Inconsistent job state");
    if (!Objects.equals(cursor, state.cursor())) throw new WorkflowAnswerOrchestrator.Rejected("Not the current rule");
    var next = WorkflowExecution.answer(previous, adapter.position(cursor),
        WorkflowExecution.Outcome.valueOf(Objects.requireNonNull(answer).name()), false);
    runtime.write(jobId, job.getOrganizationId(), revision, state.snapshot(), WorkflowLifecycle.valueOf(next.status().name()),
        adapter.identity(next.cursor()), "ANSWER", List.of(new WorkflowOutcome(cursor, answer)), new WorkflowInvalidation(List.of()));
    sync(job, adapter, next);
    em.flush();
    audit.appendHuman(job, actor, "WORKFLOW_ANSWERED", write(new Transition(previous.status().name(), next.status().name(),
        cursor, adapter.identity(next.cursor()), next.priority() == null ? null : next.priority().name())));
    return result(job);
  }

  private User actor() {
    if (identity.isAnonymous() || identity.isWorker() || identity.getToken() == null || identity.getRealUser() == null)
      throw new ForbiddenException("Authenticated user required");
    var token = tokenMapper.mapToUser(identity.getToken());
    var user = users.findByIssuerSubject(User.USER_ORGANIZATION, token.getIssuer(), token.getSubject())
        .orElseThrow(() -> new ForbiddenException("User not found"));
    if (!Objects.equals(user.getId(), identity.getRealUser().getId()) || user.getStatus() != UserStatusType.ACTIVE
        || user.getOrganization() == null || user.getOrganization().getId() == null
        || user.getOrganization().getStatus() != OrgStatusType.ACTIVE
        || !Objects.equals(user.getOrganization().getManagedId(), token.getOrganization().getManagedId())
        || user.getRoles().stream().noneMatch(r -> token.getRoles().contains(r)
            && List.of("operator", "technician", "supervisor", "administrator").contains(r.toLowerCase(java.util.Locale.ROOT))))
      throw new ForbiddenException("Current organization and role required");
    return user;
  }

  private void sync(Job job, WorkflowRehydration adapter, WorkflowExecution.State state) {
    job.setStatus(state.status().name());
    job.setCursor(write(adapter.identity(state.cursor())));
    job.setEscalationContext(state.priority() == null ? null : state.priority().name());
  }

  private Result result(Job job) {
    var state = runtime.readState(job.getId(), job.getOrganizationId()).orElseThrow();
    var events = runtime.readEvents(job.getId(), job.getOrganizationId());
    WorkflowExecution.Priority priority = null;
    if (state.lifecycle() == WorkflowLifecycle.ESCALATED) {
      var pinned = snapshot(state.snapshot());
      var adapter = new WorkflowRehydration(pinned);
      var replay = adapter.rehydrate(events.stream().flatMap(e -> e.outcomes().stream()).toList(),
          events.stream().map(WorkflowRuntimePersistence.Event::invalidation).toList(), state.lifecycle(), state.cursor());
      var position = adapter.position(state.cursor());
      if (pinned.sections().get(position.section()).rules().get(position.rule()).type()
          == nl.saxion.e6.recondition.domain.RuleType.SAFETY_GATE) priority = replay.priority();
    }
    return new Result(job.getId(), state, events, priority);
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