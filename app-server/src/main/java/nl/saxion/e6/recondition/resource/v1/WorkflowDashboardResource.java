package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.api.v1.WorkflowDashboardApi;
import nl.saxion.e6.recondition.api.v1.model.WorkflowDashboardJob;
import nl.saxion.e6.recondition.api.v1.model.WorkflowDashboardStats;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.service.WorkflowDashboardService;

@RequestScoped
@RolesAllowed({"operator", "technician", "supervisor", "administrator"})
public class WorkflowDashboardResource implements WorkflowDashboardApi {
  @Inject WorkflowDashboardService service;

  @Override
  public Response getWorkflowQueue(String view, Integer offset, Integer limit) {
    try {
      var rows = service.queue(view, offset == null ? 0 : offset, limit == null ? 25 : limit);
      return Response.ok(rows.stream().map(row -> {
        var job = (Job) row[0];
        var device = (Device) row[1];
        return new WorkflowDashboardJob().jobId(job.getId()).organizationId(job.getOrganizationId())
            .status(job.getStatus().name()).createdAt(job.getCreatedAt()).deviceIdentifier(device.getIdentifier())
            .deviceTypeId(device.getDeviceTypeId()).revision(job.getActionRevision())
            .escalationPriority(job.getEscalationContext());
      }).toList()).build();
    } catch (IllegalArgumentException e) {
      throw new BadRequestException(e.getMessage());
    }
  }

  @Override
  public Response getWorkflowStats() {
    var stats = service.stats();
    return Response.ok(new WorkflowDashboardStats().active(stats.active()).escalated(stats.escalated())
        .completed(stats.completed())).build();
  }
}