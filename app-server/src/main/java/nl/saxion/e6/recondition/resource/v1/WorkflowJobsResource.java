package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.persistence.OptimisticLockException;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;
import java.util.UUID;
import nl.saxion.e6.recondition.api.v1.WorkflowJobsApi;
import nl.saxion.e6.recondition.api.v1.model.WorkflowAnswerRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowAnswerPreview;
import nl.saxion.e6.recondition.api.v1.model.WorkflowAnswerPreviewRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowAvailability;
import nl.saxion.e6.recondition.api.v1.model.WorkflowCommandRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceRequirement;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceRequirements;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceResolution;
import nl.saxion.e6.recondition.api.v1.model.WorkflowJobEvent;
import nl.saxion.e6.recondition.api.v1.model.WorkflowJobOutcome;
import nl.saxion.e6.recondition.api.v1.model.WorkflowJobState;
import nl.saxion.e6.recondition.api.v1.model.WorkflowJobSummary;
import nl.saxion.e6.recondition.api.v1.model.WorkflowReviewHistory;
import nl.saxion.e6.recondition.api.v1.model.WorkflowReviewRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowRepairRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowRepairHistory;
import nl.saxion.e6.recondition.api.v1.model.WorkflowRuleCursor;
import nl.saxion.e6.recondition.api.v1.model.WorkflowStartRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowTechnician;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.service.JobWorkflowAnswerOrchestrator;
import nl.saxion.e6.recondition.service.JobWorkflowApplicationService;

@RequestScoped
@RolesAllowed({"operator", "technician", "supervisor", "administrator"})
public class WorkflowJobsResource implements WorkflowJobsApi {
  @Inject
  JobWorkflowApplicationService service;
  @Inject
  JobWorkflowAnswerOrchestrator answers;

  @Override
  public Response getWorkflowAvailability(Long deviceTypeId) {
    return Response.ok(new WorkflowAvailability().available(service.available(deviceTypeId))).build();
  }

  @Override
  public Response listWorkflowJobs(Integer offset, Integer limit) {
    int start = offset == null ? 0 : offset;
    int size = limit == null ? 25 : limit;
    if (start < 0 || size < 1 || size > 100) throw new BadRequestException("Invalid pagination");
    return Response.ok(service.list(start, size).stream().map(job -> new WorkflowJobSummary()
        .jobId(job.getId()).status(job.getStatus()).createdAt(job.getCreatedAt())).toList()).build();
  }

  @Override
  public Response startWorkflowJob(WorkflowStartRequest request) {
    if (request == null || request.getDeviceTypeId() == null || request.getDeviceTypeId() <= 0
        || request.getDeviceIdentifier() == null || request.getDeviceIdentifier().isBlank()
        || request.getIdempotencyToken() == null || !request.getIdempotencyToken().matches("[A-Za-z0-9._~-]{1,128}"))
      throw new BadRequestException("Device type, identifier and valid idempotency token required");
    try {
      var result = request.getIntakeEvidenceIds() == null || request.getIntakeEvidenceIds().isEmpty()
          ? service.start(request.getDeviceTypeId(), request.getDeviceIdentifier(), request.getIdempotencyToken())
          : service.start(request.getDeviceTypeId(), request.getDeviceIdentifier(), request.getIdempotencyToken(), request.getIntakeEvidenceIds());
      return Response.status(Response.Status.CREATED).entity(map(result)).build();
    } catch (JobWorkflowApplicationService.StartConflict | JobWorkflowAnswerOrchestrator.Rejected e) {
      return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).build();
    } catch (nl.saxion.e6.recondition.exceptions.NotFoundException e) {
      throw new NotFoundException(e.getMessage());
    } catch (IllegalArgumentException e) {
      return Response.status(422).entity(e.getMessage()).build();
    }
  }

  @Override
  public Response getWorkflowJob(String jobId) {
    return Response.ok(map(service.read(id(jobId)))).build();
  }

  @Override
  public Response getWorkflowEvidenceRequirements(String jobId) {
    var result = service.evidenceRequirements(id(jobId));
    var response = new WorkflowEvidenceRequirements().revision(result.revision())
        .canAttach(result.canAttach()).canWaive(result.canWaive())
        .requirements(result.requirements().stream().map(item -> new WorkflowEvidenceRequirement()
            .id(item.id()).eventId(item.eventId())
            .context(WorkflowEvidenceRequirement.ContextEnum.valueOf(item.context().name()))
            .cursor(cursor(item.cursor())).disposition(item.disposition())).toList());
    if (result.pendingDisposition() != null)
      response.pendingDisposition(WorkflowEvidenceRequirements.PendingDispositionEnum.valueOf(result.pendingDisposition().name()));
    if (result.pendingDecision() != null)
      response.pendingDecision(WorkflowEvidenceRequirements.PendingDecisionEnum.valueOf(result.pendingDecision().name()));
    return Response.ok(response).build();
  }

  @Override
  public Response resolveWorkflowEvidence(String jobId, Long requirementId, WorkflowEvidenceResolution request) {
    UUID id = id(jobId);
    if (requirementId == null || requirementId <= 0 || request == null || request.getRevision() == null
        || request.getRevision() < 0 || request.getIdempotencyToken() == null
        || !request.getIdempotencyToken().matches("[A-Za-z0-9._~-]{1,128}")
        || (request.getEvidenceId() == null) == (request.getReason() == null)
        || (request.getReason() != null && request.getReason().isBlank()))
      throw new BadRequestException("Revision, token and exactly one evidence ID or nonblank reason required");
    try {
      return Response.ok(map(service.resolveEvidence(id, request.getRevision(), requirementId,
          request.getIdempotencyToken(), request.getEvidenceId(), request.getReason()))).build();
    } catch (OptimisticLockException | JobWorkflowAnswerOrchestrator.Rejected | JobWorkflowApplicationService.StartConflict e) {
      return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).build();
    }
  }

  @Override
  public Response getWorkflowTechnicians(String jobId) {
    return Response.ok(service.technicians(id(jobId)).stream()
        .map(user -> new WorkflowTechnician().displayName(user.getDisplayName())).toList()).build();
  }

  @Override
  public Response previewWorkflowAnswer(String jobId, WorkflowAnswerPreviewRequest request) {
    UUID id = id(jobId);
    if (request == null || request.getRevision() == null || request.getRevision() < 0
        || request.getAnswer() == null || request.getCursor() == null
        || request.getCursor().getOccurrenceId() == null || request.getCursor().getOccurrenceId().isBlank()
        || request.getCursor().getRuleId() == null || request.getCursor().getRuleId().isBlank())
      throw new BadRequestException("Revision, cursor and answer required");
    var cursor = new WorkflowCursor(request.getCursor().getOccurrenceId(), request.getCursor().getRuleId());
    try {
      var preview = service.previewAnswer(id, request.getRevision(), cursor, WorkflowOutcome.Answer.valueOf(request.getAnswer().name()));
      var response = new WorkflowAnswerPreview().revision(preview.revision());
      if (preview.disposition() != null)
        response.disposition(WorkflowAnswerPreview.DispositionEnum.valueOf(preview.disposition().name()));
      return Response.ok(response).build();
    } catch (OptimisticLockException | JobWorkflowAnswerOrchestrator.Rejected e) {
      return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).build();
    }
  }

  @Override
  public Response answerWorkflowJob(String jobId, WorkflowAnswerRequest request) {
    UUID id = id(jobId);
    if (request == null || request.getRevision() == null || request.getRevision() < 0
        || request.getAnswer() == null || request.getCursor() == null
        || request.getCursor().getOccurrenceId() == null || request.getCursor().getOccurrenceId().isBlank()
        || request.getCursor().getRuleId() == null || request.getCursor().getRuleId().isBlank())
      throw new BadRequestException("Revision, cursor and answer required");
    var cursor = new WorkflowCursor(request.getCursor().getOccurrenceId(), request.getCursor().getRuleId());
    try {
      var answer = WorkflowOutcome.Answer.valueOf(request.getAnswer().name());
      var result = (request.getDefectEvidenceIds() == null || request.getDefectEvidenceIds().isEmpty())
          && (request.getFinalEvidenceIds() == null || request.getFinalEvidenceIds().isEmpty())
          ? answers.answer(id, request.getRevision(), cursor, answer)
          : answers.answer(id, request.getRevision(), cursor, answer, request.getDefectEvidenceIds(), request.getFinalEvidenceIds());
      return Response.ok(map(result)).build();
    } catch (OptimisticLockException | JobWorkflowAnswerOrchestrator.Rejected e) {
      return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).build();
    }
  }


  @Override
  public Response commandWorkflowJob(String jobId, WorkflowCommandRequest request) {
    UUID id = id(jobId);
    if (request == null || request.getRevision() == null || request.getRevision() < 0
        || request.getCommand() == null || request.getCursor() == null
        || request.getCursor().getOccurrenceId() == null || request.getCursor().getOccurrenceId().isBlank()
        || request.getCursor().getRuleId() == null || request.getCursor().getRuleId().isBlank())
      throw new BadRequestException("Revision, cursor and command required");
    if (request.getCommand() == WorkflowCommandRequest.CommandEnum.TERMINATE
        && (request.getJustification() == null || request.getJustification().isBlank()))
      throw new BadRequestException("Nonblank termination justification required");
    var cursor = new WorkflowCursor(request.getCursor().getOccurrenceId(), request.getCursor().getRuleId());
    try {
      var result = request.getCommand() == WorkflowCommandRequest.CommandEnum.TERMINATE
          ? answers.terminate(id, request.getRevision(), cursor, request.getJustification())
          : answers.command(id, request.getRevision(), cursor, WorkflowExecution.Command.valueOf(request.getCommand().name()));
      return Response.ok(map(result)).build();
    } catch (OptimisticLockException | JobWorkflowAnswerOrchestrator.Rejected e) {
      return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).build();
    }
  }

  @Override
  @RolesAllowed({"technician", "supervisor", "administrator"})
  public Response reviewWorkflowJob(String jobId, WorkflowReviewRequest request) {
    UUID id = id(jobId);
    if (request == null || request.getRevision() == null || request.getRevision() < 0
        || request.getDecision() == null || request.getJustification() == null || request.getJustification().isBlank())
      throw new BadRequestException("Revision, decision and nonblank justification required");
    try {
      var decision = WorkflowExecution.Decision.valueOf(request.getDecision().name());
      var result = request.getFinalEvidenceIds() == null || request.getFinalEvidenceIds().isEmpty()
          ? answers.review(id, request.getRevision(), decision, request.getJustification())
          : answers.review(id, request.getRevision(), decision, request.getJustification(), request.getFinalEvidenceIds());
      return Response.ok(map(result)).build();
    } catch (OptimisticLockException | JobWorkflowAnswerOrchestrator.Rejected e) {
      return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).build();
    }
  }


  @Override
  @RolesAllowed({"technician", "supervisor", "administrator"})
  public Response decideWorkflowRepair(String jobId, WorkflowRepairRequest request) {
    UUID id = id(jobId);
    if (request == null || request.getRevision() == null || request.getRevision() < 0
        || request.getDecision() == null || request.getJustification() == null || request.getJustification().isBlank())
      throw new BadRequestException("Revision, decision and nonblank justification required");
    try {
      return Response.ok(map(answers.repairDecision(id, request.getRevision(),
          WorkflowExecution.RepairDecision.valueOf(request.getDecision().name()), request.getJustification(),
          request.getFinalEvidenceIds()))).build();
    } catch (OptimisticLockException | JobWorkflowAnswerOrchestrator.Rejected e) {
      return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).build();
    }
  }

  private UUID id(String value) {
    try { return UUID.fromString(value); }
    catch (IllegalArgumentException | NullPointerException e) { throw new BadRequestException("Invalid job ID"); }
  }

  private static WorkflowRuleCursor cursor(WorkflowCursor value) {
    return value == null ? null : new WorkflowRuleCursor().occurrenceId(value.occurrenceId()).ruleId(value.ruleId());
  }

  static WorkflowJobState map(JobWorkflowApplicationService.Result result) {
    var state = result.state();
    var history = result.history().stream().map(event -> new WorkflowJobEvent().id(event.id()).type(event.type())
        .outcomes(event.outcomes().stream().map(outcome -> new WorkflowJobOutcome()
            .cursor(cursor(outcome.cursor())).answer(WorkflowJobOutcome.AnswerEnum.valueOf(outcome.answer().name())))
            .toList()).review(event.review() == null ? null : new WorkflowReviewHistory()
                .cursor(cursor(event.review().cursor()))
                .decision(WorkflowReviewHistory.DecisionEnum.valueOf(event.review().decision().name()))
                .priority(WorkflowReviewHistory.PriorityEnum.valueOf(event.review().priority().name()))
                .issuer(event.review().issuer()).subject(event.review().subject())
                .justification(event.review().justification()))
        .repair(event.repairDecision() == null ? null : new WorkflowRepairHistory()
            .cursor(cursor(event.repairDecision().cursor()))
            .decision(WorkflowRepairHistory.DecisionEnum.valueOf(event.repairDecision().decision().name()))
            .issuer(event.repairDecision().issuer()).subject(event.repairDecision().subject())
            .justification(event.repairDecision().justification()))).toList();
    return new WorkflowJobState().jobId(result.jobId()).revision(state.revision()).lifecycle(state.lifecycle().name())
        .cursor(cursor(state.cursor())).configurationPayloadId(result.configurationPayloadId()).history(history).statusInstruction(result.statusInstruction())
        .escalationPriority(result.escalationPriority() == null ? null
            : WorkflowJobState.EscalationPriorityEnum.valueOf(result.escalationPriority().name()))
        .safetyEscalationPriority(result.safetyEscalationPriority() == null ? null
            : WorkflowJobState.SafetyEscalationPriorityEnum.valueOf(result.safetyEscalationPriority().name()));
  }
}