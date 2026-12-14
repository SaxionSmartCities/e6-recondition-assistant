package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.api.v1.WorkflowEvidenceAssociationsApi;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceAssociation;
import nl.saxion.e6.recondition.api.v1.model.WorkflowRuleCursor;
import nl.saxion.e6.recondition.service.WorkflowEvidenceAssociationService;
import nl.saxion.e6.recondition.service.JobWorkflowApplicationService;
import nl.saxion.e6.recondition.service.JobWorkflowAnswerOrchestrator;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceCorrectionRequest;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceHistory;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceHistoryItem;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceCorrection;

@RequestScoped
@RolesAllowed({"operator", "technician", "supervisor", "administrator"})
public class WorkflowEvidenceAssociationsResource implements WorkflowEvidenceAssociationsApi {
  @Inject WorkflowEvidenceAssociationService service;
  @Inject JobWorkflowApplicationService workflow;

  @Override
  public Response correctWorkflowEvidence(Long jobId, WorkflowEvidenceCorrectionRequest request) {
    JobPathId.validate(jobId);
    if (jobId == null || request == null || request.getRevision() == null || request.getRevision() < 0
        || request.getOriginalId() == null || request.getCurrentId() == null || request.getReplacementId() == null
        || request.getReason() == null || request.getReason().isBlank() || request.getIdempotencyToken() == null
        || !request.getIdempotencyToken().matches("[A-Za-z0-9._~-]{1,128}"))
      throw new jakarta.ws.rs.BadRequestException("Invalid evidence correction request");
    try {
      return Response.ok(WorkflowJobsResource.map(workflow.correctEvidence(jobId, request.getRevision(),
          request.getOriginalId(), request.getCurrentId(), request.getReplacementId(), request.getReason(),
          request.getIdempotencyToken()))).build();
    } catch (jakarta.persistence.OptimisticLockException | JobWorkflowAnswerOrchestrator.Rejected
        | JobWorkflowApplicationService.StartConflict e) {
      return Response.status(Response.Status.CONFLICT).entity(e.getMessage()).build();
    }
  }

  @Override
  public Response getWorkflowEvidenceHistory(Long jobId) {
    JobPathId.validate(jobId);
    var history = service.history(jobId);
    return Response.ok(new WorkflowEvidenceHistory().revision(history.revision()).canCorrect(history.canCorrect())
        .items(history.items().stream().map(item -> new WorkflowEvidenceHistoryItem()
            .original(map(item.original())).current(map(item.current()))
            .corrections(item.corrections().stream().map(c -> new WorkflowEvidenceCorrection()
                .id(c.id()).replacement(map(c.replacement())).actorIssuer(c.actorIssuer()).actorSubject(c.actorSubject())
                .actorDisplayName(c.actorDisplayName())
                .reason(c.reason()).recordedAt(c.recordedAt())).toList())).toList())).build();
  }

  @Override
  public Response listWorkflowEvidenceAssociations(Long jobId) {
    JobPathId.validate(jobId);
    return Response.ok(service.list(jobId).stream().map(WorkflowEvidenceAssociationsResource::map).toList()).build();
  }

  private static WorkflowEvidenceAssociation map(WorkflowEvidenceAssociationService.Metadata item) {
      var result = new WorkflowEvidenceAssociation().evidenceId(item.evidenceId()).jobId(item.jobId())
          .eventId(item.eventId()).context(WorkflowEvidenceAssociation.ContextEnum.valueOf(item.context().name()))
          .filePath(item.filePath()).contentType(WorkflowEvidenceAssociation.ContentTypeEnum.fromValue(item.contentType()))
          .sha256(item.sha256()).size(item.size()).actorIssuer(item.actorIssuer())
          .actorSubject(item.actorSubject()).actorDisplayName(item.actorDisplayName()).recordedAt(item.recordedAt());
      if (item.occurrenceId() != null) result.cursor(new WorkflowRuleCursor()
          .occurrenceId(item.occurrenceId()).ruleId(item.ruleId()))
          .answer(WorkflowEvidenceAssociation.AnswerEnum.valueOf(item.answer()));
      if (item.disposition() != null)
        result.disposition(WorkflowEvidenceAssociation.DispositionEnum.valueOf(item.disposition()));
      return result;
  }
}