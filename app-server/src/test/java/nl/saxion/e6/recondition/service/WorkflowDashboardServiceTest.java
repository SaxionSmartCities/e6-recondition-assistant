package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.repository.JobDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorkflowDashboardServiceTest {
  private final WorkflowDashboardService service = new WorkflowDashboardService();
  private final User actor = new User();

  @BeforeEach
  void setup() {
    service.authorization = mock(JobAuthorization.class);
    service.jobs = mock(JobDao.class);
    var org = new Organization(); org.setId(7L);
    actor.setId(3L); actor.setOrganization(org);
    when(service.authorization.access(false)).thenReturn(actor);
  }

  @Test
  void operatorIsAssignedOnlyAndStatsUseIdenticalScope() {
    service.queue("active", 5, 10);
    service.stats();
    verify(service.jobs).dashboardQueue(7L, 3L, "active", 5, 10);
    for (String view : new String[] {"active", "escalated", "completed"})
      verify(service.jobs).dashboardCount(7L, 3L, view);
  }

  @Test
  void elevatedRolesSeeOrganizationAndAdministratorSeesAll() {
    when(service.authorization.hasVerifiedRole(actor, "technician")).thenReturn(true);
    service.queue("escalated", 0, 25);
    verify(service.jobs).dashboardQueue(7L, null, "escalated", 0, 25);
    when(service.authorization.hasVerifiedRole(actor, "administrator")).thenReturn(true);
    service.stats();
    verify(service.jobs).dashboardCount(null, null, "completed");
  }

  @Test
  void invalidInputsAndUnverifiedIdentityCannotQuery() {
    assertThrows(IllegalArgumentException.class, () -> service.queue(null, 0, 25));
    assertThrows(IllegalArgumentException.class, () -> service.queue("all", 0, 25));
    assertThrows(IllegalArgumentException.class, () -> service.queue("active", -1, 25));
    assertThrows(IllegalArgumentException.class, () -> service.queue("active", 0, 101));
    when(service.authorization.access(false)).thenThrow(new ForbiddenException());
    assertThrows(ForbiddenException.class, service::stats);
    verifyNoInteractions(service.jobs);
  }
}