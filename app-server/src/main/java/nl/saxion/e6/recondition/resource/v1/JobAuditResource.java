package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.api.v1.JobAuditApi;
import nl.saxion.e6.recondition.service.JobAuditService;

@RequestScoped
public class JobAuditResource implements JobAuditApi {
  @Inject private JobAuditService audit;

  @Override
  @RolesAllowed({"operator", "technician", "supervisor", "administrator"})
  public Response listJobAuditEvents(Long jobId) {
    JobPathId.validate(jobId);
    return Response.ok(audit.list(jobId == null ? null : jobId.toString())).build();
  }
}
