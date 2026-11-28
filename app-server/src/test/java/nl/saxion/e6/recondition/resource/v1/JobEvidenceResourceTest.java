package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.UriInfo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import nl.saxion.e6.recondition.service.JobEvidenceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JobEvidenceResourceTest {
  @TempDir Path tempDir;

  @Test
  void delegatesUploadAndPreservesOriginalIdentifier() throws Exception {
    var resource = new JobEvidenceResource();
    resource.evidence = mock(JobEvidenceService.class);
    resource.headers = mock(HttpHeaders.class);
    resource.uriInfo = mock(UriInfo.class);
    String rawId = "AAAAAAAA-AAAA-AAAA-AAAA-AAAAAAAAAAAA";
    var params = new MultivaluedHashMap<String, String>();
    params.add("evidenceId", rawId);
    when(resource.uriInfo.getPathParameters()).thenReturn(params);
    when(resource.headers.getHeaderString(HttpHeaders.CONTENT_TYPE)).thenReturn("image/png");
    byte[] bytes = {1, 2, 3};
    Path file = tempDir.resolve("upload");
    Files.write(file, bytes);
    var metadata = new JobEvidenceService.Metadata(rawId, "job", 1L, "image/png", "hash", 3);
    when(resource.evidence.upload("job", rawId, "image/png", bytes)).thenReturn(metadata);

    var response = resource.uploadJobEvidence("job", UUID.fromString(rawId), file.toFile());

    assertEquals(200, response.getStatus());
    assertSame(metadata, response.getEntity());
    verify(resource.evidence).upload("job", rawId, "image/png", bytes);
  }

  @Test
  void returnsMetadataAndContentWithSecurityHeaders() {
    var resource = new JobEvidenceResource();
    resource.evidence = mock(JobEvidenceService.class);
    resource.uriInfo = mock(UriInfo.class);
    UUID id = UUID.randomUUID();
    var params = new MultivaluedHashMap<String, String>();
    params.add("evidenceId", id.toString());
    when(resource.uriInfo.getPathParameters()).thenReturn(params);
    byte[] bytes = {1, 2};
    var metadata = new JobEvidenceService.Metadata(id.toString(), "job", 1L, "image/png", "hash", 2);
    when(resource.evidence.get("job", id.toString()))
        .thenReturn(new JobEvidenceService.Evidence(metadata, bytes));

    assertSame(metadata, resource.getJobEvidenceMetadata("job", id).getEntity());
    var response = resource.getJobEvidenceContent("job", id);
    assertSame(bytes, response.getEntity());
    assertEquals("image/png", response.getMediaType().toString());
    assertEquals("nosniff", response.getHeaderString("X-Content-Type-Options"));
    assertEquals("no-store", response.getHeaderString("Cache-Control"));
  }
}