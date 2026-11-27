package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.service.JobAuditService;

@Path("/jobs/{jobId}/audit-events")
@RequestScoped
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class JobAuditResource {
  @Inject private JobAuditService audit;

  @POST
  @RolesAllowed("service-worker")
  public Response append(@PathParam("jobId") String jobId, JobAuditService.EventInput event) {
    audit.append(jobId, event);
    return Response.noContent().build();
  }

  @GET
  @RolesAllowed({"operator", "technician", "supervisor", "administrator"})
  public Response list(@PathParam("jobId") String jobId) {
    return Response.ok(audit.list(jobId)).build();
  }
}
