package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.io.IOException;
import java.io.InputStream;
import nl.saxion.e6.recondition.service.JobEvidenceService;

@RequestScoped
@Path("/jobs/{jobId}/evidence/{evidenceId}")
@RolesAllowed({"operator", "technician", "supervisor", "administrator"})
public class JobEvidenceResource {
  @Inject JobEvidenceService evidence;

  @PUT
  @Consumes({"image/jpeg", "image/png"})
  @Produces(MediaType.APPLICATION_JSON)
  public Response upload(@PathParam("jobId") String jobId, @PathParam("evidenceId") String id,
      @jakarta.ws.rs.HeaderParam("Content-Type") String type, InputStream input) throws IOException {
    byte[] bytes = input.readNBytes(JobEvidenceService.MAX_BYTES + 1);
    return Response.ok(evidence.upload(jobId, id, type, bytes)).build();
  }

  @GET
  @Produces(MediaType.APPLICATION_JSON)
  public JobEvidenceService.Metadata metadata(@PathParam("jobId") String jobId,
      @PathParam("evidenceId") String id) {
    return evidence.get(jobId, id).metadata();
  }

  @GET
  @Path("content")
  @Produces({"image/jpeg", "image/png"})
  public Response content(@PathParam("jobId") String jobId, @PathParam("evidenceId") String id) {
    var item = evidence.get(jobId, id);
    return Response.ok(item.bytes(), item.metadata().contentType())
        .header("X-Content-Type-Options", "nosniff").header("Cache-Control", "no-store").build();
  }
}
