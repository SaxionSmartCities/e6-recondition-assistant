package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotFoundException;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.repository.JobWorkflowRuleAnswerDao;
import nl.saxion.e6.recondition.repository.JobWorkflowStateDao;
import nl.saxion.e6.recondition.repository.WorkflowEvidenceAssociationDao;

@ApplicationScoped
public class WorkflowEvidenceAssociationService {
  @Inject JobAuthorization authorization;
  @Inject JobWorkflowStateDao states;
  @Inject WorkflowEvidenceAssociationDao associations;
  @Inject JobWorkflowRuleAnswerDao answers;

  public record Metadata(UUID evidenceId, UUID jobId, long eventId, EvidenceContext context,
      String filePath, String contentType, String sha256, int size, String actorIssuer,
      String actorSubject, OffsetDateTime recordedAt, String occurrenceId, String ruleId,
      String answer, String disposition) {}

  public Set<UUID> intakeIds(UUID jobId, String startToken) {
    return associations.findByJob(jobId).stream()
        .filter(a -> a.getContext() == EvidenceContext.INTAKE)
        .filter(a -> Objects.equals(a.getEvidence().getStartToken(), startToken))
        .map(a -> a.getEvidence().getId()).collect(java.util.stream.Collectors.toSet());
  }

  /** Called inside the workflow action transaction after its event has been written. */
  public void associate(Collection<UUID> ids, User actor, UUID jobId, String startToken,
      long eventId, EvidenceContext context, WorkflowCursor cursor, String disposition) {
    if (ids == null || ids.isEmpty()) return;
    if (ids.stream().anyMatch(Objects::isNull) || Set.copyOf(ids).size() != ids.size())
      throw new JobWorkflowAnswerOrchestrator.Rejected("Invalid evidence identifiers");
    for (var id : ids.stream().sorted().toList()) {
      var evidence = associations.lockEvidence(id);
      if (evidence == null || evidence.getFile() == null
          || !Objects.equals(evidence.getOrganization().getId(), actor.getOrganization().getId())
          || !Objects.equals(evidence.getActor().getId(), actor.getId())
          || !Objects.equals(evidence.getStartToken(), startToken)
          || !Objects.equals(evidence.getJob() == null ? null : evidence.getJob().getId(),
              startToken == null ? jobId : null)
          || evidence.getContext() != context || associations.isAssociated(id))
        throw new JobWorkflowAnswerOrchestrator.Rejected("Invalid or consumed evidence");
      associations.associate(evidence, jobId, eventId, context,
          cursor == null ? null : cursor.occurrenceId(), cursor == null ? null : cursor.ruleId(), disposition);
    }
  }

  public List<Metadata> list(UUID jobId) {
    if (jobId == null) throw new jakarta.ws.rs.BadRequestException("Invalid job ID");
    authorization.authorizeJob(jobId.toString(), false);
    if (states.findSnapshot(jobId).isEmpty()) throw new NotFoundException("Workflow job not found");
    return associations.findByJob(jobId).stream().map(a -> {
      var evidence = a.getEvidence();
      var event = a.getEvent();
      String answer = null;
      if (a.getContext() == EvidenceContext.DEFECT) {
        answer = answers.findByEvent(event.getId()).stream()
            .filter(o -> o.cursor().occurrenceId().equals(a.getOccurrenceId())
                && o.cursor().ruleId().equals(a.getRuleId()))
            .findFirst().orElseThrow(() -> new IllegalStateException("Associated answer missing"))
            .answer().name();
      }
      return new Metadata(evidence.getId(), jobId, event.getId(), a.getContext(),
          evidence.getFile().getResource(), evidence.getContentType(), evidence.getSha256(),
          evidence.getFile().getFileSize(), evidence.getActor().getIssuer(), evidence.getActor().getSubject(),
          event.getRecordedAt(), a.getOccurrenceId(), a.getRuleId(), answer, a.getDisposition());
    }).toList();
  }
}