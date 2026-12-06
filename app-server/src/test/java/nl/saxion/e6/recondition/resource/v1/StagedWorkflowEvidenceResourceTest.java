package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.HttpHeaders;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import nl.saxion.e6.recondition.config.RestApplication;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.service.JobEvidenceService;
import nl.saxion.e6.recondition.service.StagedWorkflowEvidenceService;
import nl.saxion.e6.recondition.service.StagedWorkflowEvidenceService.Result;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StagedWorkflowEvidenceResourceTest {
  @TempDir Path tempDir;

  private StagedWorkflowEvidenceResource resource() {
    var resource = new StagedWorkflowEvidenceResource();
    resource.evidence = mock(StagedWorkflowEvidenceService.class);
    resource.headers = mock(HttpHeaders.class);
    when(resource.headers.getHeaderString(HttpHeaders.CONTENT_TYPE)).thenReturn("image/png");
    return resource;
  }

  @Test
  void delegatesPreStartAndReturnsMetadataOnRetry() throws Exception {
    var resource = resource();
    var id = UUID.randomUUID();
    byte[] bytes = {1, 2, 3};
    var file = tempDir.resolve("image");
    Files.write(file, bytes);
    var result = new Result(id, EvidenceContext.INTAKE, "/file", "image/png", "hash", 3, null, null, null);
    when(resource.evidence.stagePreStart(id, "token", EvidenceContext.INTAKE, "image/png", bytes)).thenReturn(result);

    for (int i = 0; i < 2; i++) {
      var response = resource.stagePreStartEvidence(id, "token", "INTAKE", file.toFile());
      assertEquals(200, response.getStatus());
      assertSame(result, response.getEntity());
    }
    verify(resource.evidence, times(2)).stagePreStart(id, "token", EvidenceContext.INTAKE, "image/png", bytes);
  }

  @Test
  void delegatesJobAndReturnsRevision() throws Exception {
    var resource = resource();
    var id = UUID.randomUUID();
    var job = UUID.randomUUID();
    byte[] bytes = {1, 2};
    var file = tempDir.resolve("image");
    Files.write(file, bytes);
    var result = new Result(id, EvidenceContext.DEFECT, "/file", "image/png", "hash", 2, 10, 20, 8L);
    when(resource.evidence.stageJob(id, job, 7L, EvidenceContext.DEFECT, "image/png", bytes)).thenReturn(result);

    var response = resource.stageJobEvidence(job, id, 7L, "DEFECT", file.toFile());
    assertEquals(200, response.getStatus());
    assertSame(result, response.getEntity());
    verify(resource.evidence).stageJob(id, job, 7L, EvidenceContext.DEFECT, "image/png", bytes);
  }

  @Test
  void rejectsMissingOrInvalidParameters() {
    var resource = resource();
    var id = UUID.randomUUID();
    assertThrows(BadRequestException.class, () -> resource.stageJobEvidence(id, id, null, "FINAL", null));
    assertThrows(BadRequestException.class, () -> resource.stagePreStartEvidence(id, "token", "invalid", null));
    assertThrows(BadRequestException.class, () -> resource.stagePreStartEvidence(id, "token", null, null));
    assertThrows(BadRequestException.class, () -> resource.stagePreStartEvidence(id, "token", "INTAKE", null));
    verifyNoInteractions(resource.evidence);
  }

  @Test
  void boundsReadAndPropagatesServiceConflict() throws Exception {
    var resource = resource();
    var id = UUID.randomUUID();
    byte[] bytes = new byte[JobEvidenceService.MAX_BYTES + 2];
    var file = tempDir.resolve("large");
    Files.write(file, bytes);
    var conflict = new ClientErrorException("conflict", 409);
    when(resource.evidence.stagePreStart(eq(id), eq("token"), eq(EvidenceContext.INTAKE), eq("image/png"), any(byte[].class)))
        .thenThrow(conflict);
    assertSame(conflict, assertThrows(ClientErrorException.class,
        () -> resource.stagePreStartEvidence(id, "token", "INTAKE", file.toFile())));
    verify(resource.evidence).stagePreStart(eq(id), eq("token"), eq(EvidenceContext.INTAKE), eq("image/png"),
        argThat(data -> data.length == JobEvidenceService.MAX_BYTES + 1));
  }

  @Test
  void registeredWithRestApplication() {
    assertTrue(new RestApplication().getClasses().contains(StagedWorkflowEvidenceResource.class));
  }
}