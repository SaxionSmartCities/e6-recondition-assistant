package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import nl.saxion.e6.recondition.api.v1.JobEvidenceApi;
import nl.saxion.e6.recondition.service.JobEvidenceService;

@RequestScoped
@RolesAllowed({"operator", "technician", "supervisor", "administrator"})
public class JobEvidenceResource implements JobEvidenceApi {
  @Inject JobEvidenceService evidence;
  @Context HttpHeaders headers;
  @Context UriInfo uriInfo;

  @Override
  public Response uploadJobEvidence(String jobId, UUID id, File body) {
    try (InputStream input = new FileInputStream(body)) {
      byte[] bytes = input.readNBytes(JobEvidenceService.MAX_BYTES + 1);
      return Response.ok(evidence.upload(jobId, evidenceId(id),
          headers.getHeaderString(HttpHeaders.CONTENT_TYPE), bytes)).build();
    } catch (IOException e) {
      throw new WebApplicationException(e);
    }
  }

  @Override
  public Response getJobEvidenceMetadata(String jobId, UUID id) {
    return Response.ok(evidence.get(jobId, evidenceId(id)).metadata()).build();
  }

  @Override
  public Response getJobEvidenceContent(String jobId, UUID id) {
    var item = evidence.get(jobId, evidenceId(id));
    return Response.ok(item.bytes(), item.metadata().contentType())
        .header("X-Content-Type-Options", "nosniff").header("Cache-Control", "no-store").build();
  }

  private String evidenceId(UUID id) {
    return uriInfo.getPathParameters().getFirst("evidenceId");
  }
}
