package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.FileDescriptor;
import nl.saxion.e6.recondition.domain.entity.JobWorkflowEvent;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.StagedWorkflowEvidence;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceAssociation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;
import nl.saxion.e6.recondition.repository.JobWorkflowRuleAnswerDao;
import nl.saxion.e6.recondition.repository.WorkflowEvidenceAssociationDao;
import nl.saxion.e6.recondition.repository.WorkflowEvidenceCorrectionDao;
import org.junit.jupiter.api.Test;

class WorkflowEvidenceAssociationServiceTest {
  private final WorkflowEvidenceAssociationService service = new WorkflowEvidenceAssociationService();
  private final Long jobId = 1L;

  WorkflowEvidenceAssociationServiceTest() {
    service.authorization = mock(JobAuthorization.class);
    service.associations = mock(WorkflowEvidenceAssociationDao.class);
    service.answers = mock(JobWorkflowRuleAnswerDao.class);
    service.corrections = mock(WorkflowEvidenceCorrectionDao.class);
  }

  @Test void associationValidatesScopeAndConsumptionBeforeWriting() {
    var id = UUID.randomUUID();
    var actor = mock(User.class);
    var organization = mock(Organization.class);
    var evidence = mock(StagedWorkflowEvidence.class);
    var job = mock(Job.class);
    when(actor.getId()).thenReturn(2L);
    when(actor.getOrganization()).thenReturn(organization);
    when(organization.getId()).thenReturn(1L);
    when(evidence.getOrganization()).thenReturn(organization);
    when(evidence.getActor()).thenReturn(actor);
    when(evidence.getFile()).thenReturn(mock(FileDescriptor.class));
    when(evidence.getJob()).thenReturn(job);
    when(job.getId()).thenReturn(jobId);
    when(evidence.getContext()).thenReturn(EvidenceContext.DEFECT);
    when(service.associations.lockEvidence(id)).thenReturn(evidence);
    var cursor = new WorkflowCursor("occurrence", "rule");
    service.associate(List.of(id), actor, jobId, null, 7, EvidenceContext.DEFECT, cursor, null);
    verify(service.associations).associate(evidence, jobId, 7, EvidenceContext.DEFECT, "occurrence", "rule", null);
    reset(service.associations);
    when(service.associations.lockEvidence(id)).thenReturn(evidence);
    when(service.associations.isAssociated(id)).thenReturn(true);
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> service.associate(List.of(id), actor, jobId, null, 8, EvidenceContext.DEFECT, cursor, null));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> service.associate(List.of(id), actor, 2L, null, 8, EvidenceContext.DEFECT, cursor, null));
    assertThrows(JobWorkflowAnswerOrchestrator.Rejected.class,
        () -> service.associate(List.of(id), actor, jobId, null, 8, EvidenceContext.FINAL, null, "COMPLETED"));
    verify(service.associations, never()).associate(any(), anyLong(), anyLong(), any(), any(), any(), any());
  }

  @Test void accessIsCheckedBeforeReadingMetadata() {
    doThrow(new ForbiddenException()).when(service.authorization).authorizeJob(jobId.toString(), false);
    assertThrows(ForbiddenException.class, () -> service.list(jobId));
    verifyNoInteractions(service.associations, service.answers);
  }

  @Test void missingWorkflowIsNotAnEmptyList() {
    var job = mock(Job.class);
    when(service.authorization.job(jobId.toString(), false)).thenReturn(job);
    assertThrows(NotFoundException.class, () -> service.list(jobId));
    verifyNoInteractions(service.associations);
  }

  @Test void workflowWithNoAssociationsReturnsEmptyList() {
    var job = mock(Job.class);
    when(job.getConfigurationPayload()).thenReturn(mock(ConfigurationPayload.class));
    when(service.authorization.job(jobId.toString(), false)).thenReturn(job);
    when(service.associations.findByJob(jobId)).thenReturn(List.of());
    assertTrue(service.list(jobId).isEmpty());
    verify(service.authorization).authorizeJob(jobId.toString(), false);
    verifyNoInteractions(service.answers);
  }

  @Test void mapsTheAnswerAtTheExactAssociatedCursor() {
    var job = mock(Job.class);
    when(job.getConfigurationPayload()).thenReturn(mock(ConfigurationPayload.class));
    when(service.authorization.job(jobId.toString(), false)).thenReturn(job);
    var association = mock(WorkflowEvidenceAssociation.class);
    var evidence = mock(StagedWorkflowEvidence.class);
    var event = mock(JobWorkflowEvent.class);
    var file = mock(FileDescriptor.class);
    var actor = mock(User.class);
    var evidenceId = UUID.randomUUID();
    var recordedAt = OffsetDateTime.now();
    when(service.associations.findByJob(jobId)).thenReturn(List.of(association));
    when(association.getEvidence()).thenReturn(evidence);
    when(association.getEvent()).thenReturn(event);
    when(association.getContext()).thenReturn(EvidenceContext.DEFECT);
    when(association.getOccurrenceId()).thenReturn("section");
    when(association.getRuleId()).thenReturn("rule");
    when(event.getId()).thenReturn(7L);
    when(event.getRecordedAt()).thenReturn(recordedAt);
    when(evidence.getId()).thenReturn(evidenceId);
    when(evidence.getFile()).thenReturn(file);
    when(evidence.getActor()).thenReturn(actor);
    when(evidence.getContentType()).thenReturn("image/png");
    when(evidence.getSha256()).thenReturn("digest");
    when(file.getResource()).thenReturn("ab/cd/file");
    when(file.getFileSize()).thenReturn(123);
    when(actor.getIssuer()).thenReturn("issuer");
    when(actor.getSubject()).thenReturn("subject");
    when(actor.getDisplayName()).thenReturn("Actor Display");
    when(service.answers.findByEvent(7L)).thenReturn(List.of(
        new WorkflowOutcome(new WorkflowCursor("other", "rule"), WorkflowOutcome.Answer.PASS),
        new WorkflowOutcome(new WorkflowCursor("section", "rule"), WorkflowOutcome.Answer.FAIL)));
    var result = service.list(jobId).getFirst();
    assertEquals(evidenceId, result.evidenceId());
    assertEquals("FAIL", result.answer());
    assertEquals("ab/cd/file", result.filePath());
    assertEquals("issuer", result.actorIssuer());
    assertEquals("Actor Display", result.actorDisplayName());
    assertEquals(recordedAt, result.recordedAt());
    assertNull(result.disposition());
  }

  @Test void historyContainsCompleteChainButNoReplacementRootsAndReflectsPermission() {
    var actor = mock(User.class);
    var job = mock(Job.class);
    when(job.getOrganizationId()).thenReturn(1L);
    when(job.getConfigurationPayload()).thenReturn(mock(ConfigurationPayload.class));
    when(job.getStatus()).thenReturn(nl.saxion.e6.recondition.domain.JobStatus.IN_PROGRESS);
    when(job.getVersion()).thenReturn(9L);
    when(service.authorization.authorizeJob(jobId.toString(), false)).thenReturn(actor);
    when(service.authorization.job(jobId.toString(), true)).thenReturn(job);
    var original = association();
    var replacement = association();
    var latest = association();
    var first = mock(nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceCorrection.class);
    var second = mock(nl.saxion.e6.recondition.domain.entity.WorkflowEvidenceCorrection.class);
    when(first.getOriginal()).thenReturn(original); when(second.getOriginal()).thenReturn(original);
    when(first.getReplacement()).thenReturn(replacement); when(second.getReplacement()).thenReturn(latest);
    when(first.getActor()).thenReturn(actor); when(second.getActor()).thenReturn(actor);
    when(first.getReason()).thenReturn("first"); when(second.getReason()).thenReturn("second");
    when(service.associations.findByJob(jobId)).thenReturn(List.of(original, replacement, latest));
    when(service.corrections.findByJob(jobId)).thenReturn(List.of(first, second));
    var history = service.history(jobId);
    assertEquals(9, history.revision());
    assertTrue(history.canCorrect());
    assertEquals(1, history.items().size());
    assertEquals(original.getEvidence().getId(), history.items().getFirst().original().evidenceId());
    assertEquals(latest.getEvidence().getId(), history.items().getFirst().current().evidenceId());
    assertEquals(List.of("first", "second"), history.items().getFirst().corrections().stream().map(WorkflowEvidenceAssociationService.Correction::reason).toList());
    when(service.authorization.job(jobId.toString(), false)).thenReturn(job);
    assertEquals(1, service.list(jobId).size());
    doThrow(new ForbiddenException()).when(service.authorization).authorizeEvidence(actor, job);
    assertFalse(service.history(jobId).canCorrect());
  }

  private WorkflowEvidenceAssociation association() {
    var a = mock(WorkflowEvidenceAssociation.class);
    var evidence = mock(StagedWorkflowEvidence.class);
    var event = mock(JobWorkflowEvent.class);
    when(a.getEvidence()).thenReturn(evidence);
    when(a.getEvent()).thenReturn(event);
    when(evidence.getId()).thenReturn(UUID.randomUUID());
    when(evidence.getFile()).thenReturn(mock(FileDescriptor.class));
    when(evidence.getActor()).thenReturn(mock(User.class));
    return a;
  }
}