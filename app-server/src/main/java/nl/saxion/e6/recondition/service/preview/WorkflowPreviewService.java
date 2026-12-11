package nl.saxion.e6.recondition.service.preview;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotAuthorizedException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.security.PreviewTokenCodec;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.WorkflowSnapshotResolver;

/** Authorizes and executes previews without creating operational workflow state. */
@ApplicationScoped
public class WorkflowPreviewService {
  @Inject SecurityIdentity identity;
  @Inject DeviceTypeDao deviceTypes;
  @Inject ConfigurationPayloadDao payloads;
  @Inject WorkflowSnapshotResolver resolver;
  @Inject PreviewTokenCodec tokens;
  @Inject ObjectMapper mapper;

  public record Created(String token, WorkflowSnapshot snapshot, WorkflowPreviewReplay.Result state) {}
  public enum EventType { ANSWER, COMMAND, REVIEW, REPAIR_DECISION, RESOLVE_EVIDENCE }
  public enum EvidenceAction { ATTACH, WAIVE }
  public record Event(
      EventType type,
      WorkflowCursor cursor,
      WorkflowExecution.Outcome outcome,
      WorkflowExecution.Command command,
      WorkflowExecution.Decision decision,
      WorkflowExecution.RepairDecision repairDecision,
      EvidenceAction evidenceAction,
      String justification) {
    public Event(EventType type, WorkflowCursor cursor, WorkflowExecution.Outcome outcome,
        WorkflowExecution.Command command, WorkflowExecution.Decision decision, String justification) {
      this(type, cursor, outcome, command, decision, null, null, justification);
    }
  }
  public record Request(String token, List<Event> events) {}

  @Transactional
  public Created create(long deviceTypeId) throws NotFoundException {
    User actor = actor();
    var device = deviceTypes.find(deviceTypeId).orElseThrow(() -> new NotFoundException("Device type not found"));
    ConfigurationPayload stored = resolver.previewAndPersist(device, actor.getOrganization());
    WorkflowSnapshot snapshot = readSnapshot(stored, stored.getChecksum());
    String token = tokens.issue(stored.getId(), stored.getChecksum(), actor.getOrganization().getId());
    return new Created(token, snapshot, replay(snapshot, List.of()));
  }

  @Transactional
  public WorkflowPreviewReplay.Result execute(Request request) {
    User actor = actor();
    if (request == null || request.events() == null || request.events().size() > WorkflowPreviewReplay.MAX_EVENTS) {
      throw new BadRequestException("Invalid preview history");
    }
    var claims = tokens.verify(request.token()).orElseThrow(() -> new BadRequestException("Invalid preview token"));
    if (!Objects.equals(claims.organizationId(), actor.getOrganization().getId())) {
      throw new ForbiddenException();
    }
    var stored = payloads.find(claims.snapshotId()).orElseThrow(() -> new BadRequestException("Invalid preview token"));
    WorkflowSnapshot snapshot = readSnapshot(stored, claims.checksum());
    try {
      List<WorkflowPreviewReplay.Event> events = request.events().stream().map(WorkflowPreviewService::event).toList();
      return replay(snapshot, events);
    } catch (IllegalArgumentException | IllegalStateException | NullPointerException e) {
      throw new BadRequestException("Invalid or stale preview history", e);
    }
  }

  private User actor() {
    if (identity.isAnonymous()) throw new NotAuthorizedException("Bearer");
    if (identity.isWorker()) throw new ForbiddenException();
    User user = identity.getRealUser();
    if (user == null) throw new NotAuthorizedException("Bearer");
    if (user.getStatus() != UserStatusType.ACTIVE || user.getOrganization() == null
        || user.getOrganization().getId() == null || user.getRoles() == null
        || user.getRoles().stream().noneMatch(r -> "SUPERVISOR".equalsIgnoreCase(r)
            || "ADMINISTRATOR".equalsIgnoreCase(r))) throw new ForbiddenException();
    return user;
  }

  private WorkflowSnapshot readSnapshot(ConfigurationPayload payload, String expected) {
    try {
      String digest = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256")
          .digest(payload.getPayload().getBytes(StandardCharsets.UTF_8)));
      if (!WorkflowSnapshotResolver.SNAPSHOT_SCHEMA.equals(payload.getSchemaVersion())
          || !Objects.equals(expected, payload.getChecksum()) || !Objects.equals(expected, digest)) {
        throw new IllegalStateException("Preview snapshot integrity failure");
      }
      return mapper.readValue(payload.getPayload(), WorkflowSnapshot.class);
    } catch (JsonProcessingException | NoSuchAlgorithmException e) {
      throw new IllegalStateException("Invalid preview snapshot", e);
    }
  }

  private static WorkflowPreviewReplay.Result replay(WorkflowSnapshot snapshot, List<WorkflowPreviewReplay.Event> events) {
    return new WorkflowPreviewReplay().replay(snapshot,
        new WorkflowPreviewReplay.History(WorkflowPreviewReplay.EvidenceEligibility.FREE, events));
  }

  private static WorkflowPreviewReplay.Event event(Event e) {
    Objects.requireNonNull(e);
    Objects.requireNonNull(e.type());
    if (e.justification() != null && e.justification().length() > 4096) throw new IllegalArgumentException();
    return switch (e.type()) {
      case ANSWER -> {
        if (e.command() != null || e.decision() != null || e.repairDecision() != null || e.evidenceAction() != null || e.justification() != null) throw new IllegalArgumentException();
        yield new WorkflowPreviewReplay.Answer(e.cursor(), e.outcome());
      }
      case COMMAND -> {
        if (e.outcome() != null || e.decision() != null || e.repairDecision() != null || e.evidenceAction() != null || e.justification() != null) throw new IllegalArgumentException();
        yield new WorkflowPreviewReplay.Command(e.cursor(), e.command());
      }
      case REVIEW -> {
        if (e.outcome() != null || e.command() != null || e.repairDecision() != null || e.evidenceAction() != null) throw new IllegalArgumentException();
        yield new WorkflowPreviewReplay.Review(e.cursor(), e.decision(), e.justification());
      }
      case REPAIR_DECISION -> {
        if (e.outcome() != null || e.command() != null || e.decision() != null || e.evidenceAction() != null || e.repairDecision() == null) throw new IllegalArgumentException();
        yield new WorkflowPreviewReplay.Repair(e.cursor(), e.repairDecision(), e.justification());
      }
      case RESOLVE_EVIDENCE -> {
        if (e.outcome() != null || e.command() != null || e.decision() != null || e.repairDecision() != null) throw new IllegalArgumentException();
        boolean waived = e.evidenceAction() == EvidenceAction.WAIVE;
        yield new WorkflowPreviewReplay.ResolveEvidence(e.cursor(), waived);
      }
    };
  }
}