package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.api.v1.WorkflowDashboardApi;
import nl.saxion.e6.recondition.api.v1.model.WorkflowDashboardEscalation;
import nl.saxion.e6.recondition.api.v1.model.WorkflowDashboardJob;
import nl.saxion.e6.recondition.api.v1.model.WorkflowDashboardStats;
import nl.saxion.e6.recondition.service.WorkflowDashboardService;

@RequestScoped
@RolesAllowed({"operator", "technician", "supervisor", "administrator"})
public class WorkflowDashboardResource implements WorkflowDashboardApi {
  @Inject WorkflowDashboardService service;

  @Override
  public Response getWorkflowQueue(String view, Integer offset, Integer limit) {
    try {
      var rows = service.queue(view, offset == null ? 0 : offset, limit == null ? 25 : limit);
      return Response.ok(rows.stream().map(WorkflowDashboardResource::toApi).toList()).build();
    } catch (IllegalArgumentException e) {
      throw new BadRequestException(e.getMessage());
    }
  }

  private static WorkflowDashboardJob toApi(WorkflowDashboardService.QueueEntry entry) {
    var job = entry.row().job();
    var device = entry.row().device();
    var escalation = entry.escalation();
    return new WorkflowDashboardJob().jobId(job.getId()).organizationId(job.getOrganizationId())
        .status(job.getStatus().name()).createdAt(job.getCreatedAt()).lastActivityAt(entry.lastActivityAt())
        .deviceIdentifier(device.getIdentifier()).deviceTypeId(device.getDeviceTypeId())
        .deviceFamilyId(entry.row().deviceFamilyId()).operatorDisplayName(entry.row().operatorDisplayName())
        .currentSectionKey(entry.sectionKey()).currentSectionName(entry.sectionName())
        .revision(job.getActionRevision())
        .escalation(escalation == null ? null : new WorkflowDashboardEscalation()
            .escalatedAt(escalation.escalatedAt())
            .cause(WorkflowDashboardEscalation.CauseEnum.valueOf(escalation.cause().name()))
            .ruleId(escalation.ruleId()).ruleDisplayName(escalation.ruleDisplayName()));
  }

  @Override
  public Response getWorkflowStats() {
    var stats = service.stats();
    return Response.ok(new WorkflowDashboardStats().active(stats.active()).escalated(stats.escalated())
        .completed(stats.completed())).build();
  }
}