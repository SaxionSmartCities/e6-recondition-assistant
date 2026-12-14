package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceAssociation;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.service.WorkflowEvidenceAssociationService;
import org.junit.jupiter.api.Test;

class WorkflowEvidenceAssociationsResourceTest {
  @Test void mapsTypedAssociations() {
    var resource = new WorkflowEvidenceAssociationsResource();
    resource.service = mock(WorkflowEvidenceAssociationService.class);
    var job = 42L;
    var id = UUID.randomUUID();
    var now = OffsetDateTime.now();
    when(resource.service.list(job)).thenReturn(List.of(
        new WorkflowEvidenceAssociationService.Metadata(id, job, 1, EvidenceContext.DEFECT,
            "path", "image/png", "hash", 10, "issuer", "subject", "Operator One", now, "occ", "rule", "FAIL", null),
        new WorkflowEvidenceAssociationService.Metadata(id, job, 2, EvidenceContext.FINAL,
            "path", "image/jpeg", "hash", 10, "issuer", "subject", "Operator One", now, null, null, null, "SCRAPPED")));
    var response = resource.listWorkflowEvidenceAssociations(job);
    var items = (List<?>) response.getEntity();
    var defect = (WorkflowEvidenceAssociation) items.get(0);
    var terminal = (WorkflowEvidenceAssociation) items.get(1);
    assertEquals(WorkflowEvidenceAssociation.AnswerEnum.FAIL, defect.getAnswer());
    assertEquals("occ", defect.getCursor().getOccurrenceId());
    assertEquals("Operator One", defect.getActorDisplayName());
    assertEquals(WorkflowEvidenceAssociation.DispositionEnum.SCRAPPED, terminal.getDisposition());
    assertNull(terminal.getCursor());
    assertEquals(200, response.getStatus());
  }

  @Test void mapsHistoryAndRejectsInvalidCorrection() {
    var resource = new WorkflowEvidenceAssociationsResource();
    resource.service = mock(WorkflowEvidenceAssociationService.class);
    resource.workflow = mock(nl.saxion.e6.recondition.service.JobWorkflowApplicationService.class);
    var job = 42L;
    var original = new WorkflowEvidenceAssociationService.Metadata(UUID.randomUUID(), job, 1,
        EvidenceContext.INTAKE, "path", "image/png", "hash", 10, "issuer", "subject", "Original Operator",
        OffsetDateTime.now(), null, null, null, null);
    var correction = new WorkflowEvidenceAssociationService.Correction(3, original, "i", "s", "Correction Actor", "reason", OffsetDateTime.now());
    when(resource.service.history(job)).thenReturn(new WorkflowEvidenceAssociationService.History(7, true,
        List.of(new WorkflowEvidenceAssociationService.HistoryItem(original, original, List.of(correction)))));
    var result = (nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceHistory) resource.getWorkflowEvidenceHistory(job).getEntity();
    assertEquals(7, result.getRevision());
    assertTrue(result.getCanCorrect());
    assertEquals("Original Operator", result.getItems().getFirst().getOriginal().getActorDisplayName());
    assertEquals("Correction Actor", result.getItems().getFirst().getCorrections().getFirst().getActorDisplayName());
    assertEquals("reason", result.getItems().getFirst().getCorrections().getFirst().getReason());
    assertThrows(jakarta.ws.rs.BadRequestException.class, () -> resource.correctWorkflowEvidence(job,
        new nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceCorrectionRequest()));
    verifyNoInteractions(resource.workflow);
  }

  @Test void correctionDelegatesAndMapsStaleRevisionToConflict() {
    var resource = new WorkflowEvidenceAssociationsResource();
    resource.workflow = mock(nl.saxion.e6.recondition.service.JobWorkflowApplicationService.class);
    var job = 42L;
    var original = UUID.randomUUID();
    var current = UUID.randomUUID();
    var replacement = UUID.randomUUID();
    var request = new nl.saxion.e6.recondition.api.v1.model.WorkflowEvidenceCorrectionRequest()
        .revision(5L).originalId(original).currentId(current).replacementId(replacement)
        .reason("wrong photo").idempotencyToken("token");
    when(resource.workflow.correctEvidence(job, 5, original, current, replacement, "wrong photo", "token"))
        .thenThrow(new jakarta.persistence.OptimisticLockException());
    assertEquals(409, resource.correctWorkflowEvidence(job, request).getStatus());
    verify(resource.workflow).correctEvidence(job, 5, original, current, replacement, "wrong photo", "token");
  }
}