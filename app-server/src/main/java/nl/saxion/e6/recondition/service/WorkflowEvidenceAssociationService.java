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
import nl.saxion.e6.recondition.repository.WorkflowEvidenceAssociationDao;
import nl.saxion.e6.recondition.repository.WorkflowEvidenceCorrectionDao;

@ApplicationScoped
public class WorkflowEvidenceAssociationService {
  @Inject JobAuthorization authorization;
  @Inject WorkflowEvidenceAssociationDao associations;
  @Inject JobWorkflowRuleAnswerDao answers;
  @Inject WorkflowEvidenceCorrectionDao corrections;

  public record Metadata(UUID evidenceId, Long jobId, long eventId, EvidenceContext context,
      String filePath, String contentType, String sha256, int size, String actorIssuer,
      String actorSubject, String actorDisplayName, OffsetDateTime recordedAt, String occurrenceId, String ruleId,
      String answer, String disposition) {}

  public record Correction(long id, Metadata replacement, String actorIssuer, String actorSubject,
      String actorDisplayName, String reason, OffsetDateTime recordedAt) {}
  public record HistoryItem(Metadata original, Metadata current, List<Correction> corrections) {}
  public record History(long revision, boolean canCorrect, List<HistoryItem> items) {}

  @jakarta.transaction.Transactional
  public History history(Long jobId) {
    if (jobId == null) throw new jakarta.ws.rs.BadRequestException("Invalid job ID");
    var actor = authorization.authorizeJob(jobId.toString(), false);
    var job = authorization.job(jobId.toString(), true);
    authorization.authorizeOwner(actor, job);
    if (job.getConfigurationPayload() == null) throw new NotFoundException("Workflow job not found");
    boolean canCorrect = true;
    try { authorization.authorizeEvidence(actor, job); }
    catch (jakarta.ws.rs.ForbiddenException e) { canCorrect = false; }
    if (job.getStatus().isTerminal()) canCorrect = false;
    var all = associations.findByJob(jobId);
    var chain = corrections.findByJob(jobId);
    var replacements = chain.stream().map(c -> c.getReplacement().getEvidence().getId()).collect(java.util.stream.Collectors.toSet());
    var items = all.stream().filter(a -> !replacements.contains(a.getEvidence().getId())).map(original -> {
      var entries = chain.stream().filter(c -> c.getOriginal().getEvidence().getId().equals(original.getEvidence().getId()))
          .map(c -> new Correction(c.getId(), metadata(c.getReplacement(), jobId), c.getActor().getIssuer(),
              c.getActor().getSubject(), c.getActor().getDisplayName(), c.getReason(), c.getRecordedAt())).toList();
      var first = metadata(original, jobId);
      return new HistoryItem(first, entries.isEmpty() ? first : entries.getLast().replacement(), entries);
    }).toList();
    return new History(job.getVersion(), canCorrect, items);
  }

  public Set<UUID> intakeIds(Long jobId, String startToken) {
    return associations.findByJob(jobId).stream()
        .filter(a -> a.getContext() == EvidenceContext.INTAKE)
        .filter(a -> Objects.equals(a.getEvidence().getStartToken(), startToken))
        .map(a -> a.getEvidence().getId()).collect(java.util.stream.Collectors.toSet());
  }

  /** Called inside the workflow action transaction after its event has been written. */
  public void associate(Collection<UUID> ids, User actor, Long jobId, String startToken,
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

  @jakarta.transaction.Transactional
  public List<Metadata> list(Long jobId) {
    if (jobId == null) throw new jakarta.ws.rs.BadRequestException("Invalid job ID");
    authorization.authorizeJob(jobId.toString(), false);
    var job = authorization.job(jobId.toString(), false);
    if (job.getConfigurationPayload() == null) throw new NotFoundException("Workflow job not found");
    var replacements = corrections.findByJob(jobId).stream().map(c -> c.getReplacement().getEvidence().getId())
        .collect(java.util.stream.Collectors.toSet());
    return associations.findByJob(jobId).stream().filter(a -> !replacements.contains(a.getEvidence().getId()))
        .map(a -> metadata(a, jobId)).toList();
  }

  private Metadata metadata(nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceAssociation a, Long jobId) {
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
          evidence.getActor().getDisplayName(), event.getRecordedAt(), a.getOccurrenceId(), a.getRuleId(),
          answer, a.getDisposition());
  }
}