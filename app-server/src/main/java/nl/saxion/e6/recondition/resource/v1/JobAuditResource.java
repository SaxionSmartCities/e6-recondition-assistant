package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.api.v1.JobAuditApi;
import nl.saxion.e6.recondition.api.v1.model.JobAuditEventInput;
import nl.saxion.e6.recondition.service.JobAuditService;

@RequestScoped
public class JobAuditResource implements JobAuditApi {
  @Inject private JobAuditService audit;

  @Override
  @RolesAllowed("service-worker")
  public Response appendJobAuditEvent(String jobId, JobAuditEventInput event) {
    audit.append(jobId, event == null ? null : new JobAuditService.EventInput(
        event.getEventId(), event.getEventType(), event.getDetail()));
    return Response.noContent().build();
  }

  @Override
  @RolesAllowed({"operator", "technician", "supervisor", "administrator"})
  public Response listJobAuditEvents(String jobId) {
    return Response.ok(audit.list(jobId)).build();
  }
}
