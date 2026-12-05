package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import nl.saxion.e6.recondition.repository.JobDao;

@ApplicationScoped
public class WorkflowDashboardService {
  @Inject JobAuthorization authorization;
  @Inject JobDao jobs;

  private record Scope(Long organizationId, Long operatorId) {}
  public record Stats(long active, long escalated, long completed) {}

  private Scope scope() {
    var actor = authorization.access(false);
    if (authorization.hasVerifiedRole(actor, "administrator")) return new Scope(null, null);
    boolean elevated = authorization.hasVerifiedRole(actor, "supervisor")
        || authorization.hasVerifiedRole(actor, "technician");
    return new Scope(actor.getOrganization().getId(), elevated ? null : actor.getId());
  }

  @Transactional
  public List<Object[]> queue(String view, int offset, int limit) {
    if (view == null || !List.of("active", "escalated", "completed").contains(view) || offset < 0 || limit < 1 || limit > 100)
      throw new IllegalArgumentException("Invalid view or pagination");
    var scope = scope();
    return jobs.dashboardQueue(scope.organizationId(), scope.operatorId(), view, offset, limit);
  }

  @Transactional
  public Stats stats() {
    var scope = scope();
    return new Stats(jobs.dashboardCount(scope.organizationId(), scope.operatorId(), "active"),
        jobs.dashboardCount(scope.organizationId(), scope.operatorId(), "escalated"),
        jobs.dashboardCount(scope.organizationId(), scope.operatorId(), "completed"));
  }
}