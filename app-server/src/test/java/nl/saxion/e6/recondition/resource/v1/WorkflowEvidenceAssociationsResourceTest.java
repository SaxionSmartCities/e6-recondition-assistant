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
    var job = UUID.randomUUID();
    var id = UUID.randomUUID();
    var now = OffsetDateTime.now();
    when(resource.service.list(job)).thenReturn(List.of(
        new WorkflowEvidenceAssociationService.Metadata(id, job, 1, EvidenceContext.DEFECT,
            "path", "image/png", "hash", 10, "issuer", "subject", now, "occ", "rule", "FAIL", null),
        new WorkflowEvidenceAssociationService.Metadata(id, job, 2, EvidenceContext.FINAL,
            "path", "image/jpeg", "hash", 10, "issuer", "subject", now, null, null, null, "SCRAPPED")));
    var response = resource.listWorkflowEvidenceAssociations(job);
    var items = (List<?>) response.getEntity();
    var defect = (WorkflowEvidenceAssociation) items.get(0);
    var terminal = (WorkflowEvidenceAssociation) items.get(1);
    assertEquals(WorkflowEvidenceAssociation.AnswerEnum.FAIL, defect.getAnswer());
    assertEquals("occ", defect.getCursor().getOccurrenceId());
    assertEquals(WorkflowEvidenceAssociation.DispositionEnum.SCRAPPED, terminal.getDisposition());
    assertNull(terminal.getCursor());
    assertEquals(200, response.getStatus());
  }
}