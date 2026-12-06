package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import java.util.UUID;
import nl.saxion.e6.recondition.api.v1.WorkflowEvidenceAssociationsApi;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceAssociation;
import nl.saxion.e6.recondition.api.v1.model.WorkflowRuleCursor;
import nl.saxion.e6.recondition.service.WorkflowEvidenceAssociationService;

@RequestScoped
@RolesAllowed({"operator", "technician", "supervisor", "administrator"})
public class WorkflowEvidenceAssociationsResource implements WorkflowEvidenceAssociationsApi {
  @Inject WorkflowEvidenceAssociationService service;

  @Override
  public Response listWorkflowEvidenceAssociations(UUID jobId) {
    return Response.ok(service.list(jobId).stream().map(item -> {
      var result = new WorkflowEvidenceAssociation().evidenceId(item.evidenceId()).jobId(item.jobId())
          .eventId(item.eventId()).context(WorkflowEvidenceAssociation.ContextEnum.valueOf(item.context().name()))
          .filePath(item.filePath()).contentType(WorkflowEvidenceAssociation.ContentTypeEnum.fromValue(item.contentType()))
          .sha256(item.sha256()).size(item.size()).actorIssuer(item.actorIssuer())
          .actorSubject(item.actorSubject()).recordedAt(item.recordedAt());
      if (item.occurrenceId() != null) result.cursor(new WorkflowRuleCursor()
          .occurrenceId(item.occurrenceId()).ruleId(item.ruleId()))
          .answer(WorkflowEvidenceAssociation.AnswerEnum.valueOf(item.answer()));
      if (item.disposition() != null)
        result.disposition(WorkflowEvidenceAssociation.DispositionEnum.valueOf(item.disposition()));
      return result;
    }).toList()).build();
  }
}