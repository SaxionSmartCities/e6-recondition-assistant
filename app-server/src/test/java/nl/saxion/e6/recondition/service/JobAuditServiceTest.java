package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import java.util.List;
import java.util.Set;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.repository.JobAuditDao;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobAuditServiceTest {
  @Mock JobAuthorization authorization;
  @Mock JobAuditDao auditDao;
  @InjectMocks JobAuditService service;

  @Test
  void rejectsUntrustedWorkerAndMissingSubjectBeforeWriting() {
    var event = new JobAuditService.EventInput("event", "STEP", "detail");
    assertThrows(ForbiddenException.class, () -> service.append("1", event));
    verifyNoInteractions(authorization);
    verifyNoInteractions(auditDao);
  }

  @Test
  void authenticatedWorkerCannotAppendLegacyAudit() {
    assertThrows(ForbiddenException.class, () -> service.append("1",
        new JobAuditService.EventInput("event", "STEP", "detail")));
    verifyNoInteractions(authorization);
    verifyNoInteractions(auditDao);
  }

  @Test
  void readAuthorizationPrecedesDatabaseAccess() {
    doThrow(new ForbiddenException()).when(authorization).authorizeJob("1", false);
    assertThrows(ForbiddenException.class, () -> service.list("1"));
    verifyNoInteractions(auditDao);
  }

  @Test
  void historyReadMatrixUsesJobAuthorizationAndJobOrganization() throws Exception {
    var auth = spy(new JobAuthorization());
    var target = new JobAuditService();
    var authField = JobAuditService.class.getDeclaredField("authorization");
    authField.setAccessible(true);
    authField.set(target, auth);
    var daoField = JobAuditService.class.getDeclaredField("auditDao");
    daoField.setAccessible(true);
    daoField.set(target, auditDao);
    var org = new Organization(); org.setId(10L);
    var user = new User(); user.setOrganization(org);
    var job = mock(Job.class);
    when(job.getId()).thenReturn(1L);
    doReturn(user).when(auth).access(false);
    doReturn(job).when(auth).job("1", false);
    for (String role : List.of("operator", "technician", "supervisor", "administrator")) {
      user.setRoles(Set.of(role));
      doReturn(role.equals("administrator")).when(auth).hasVerifiedRole(user, "administrator");
      for (boolean sameOrg : List.of(true, false)) {
        reset(auditDao);
        when(job.getOrganizationId()).thenReturn(sameOrg ? 10L : 11L);
        if (sameOrg || role.equals("administrator")) {
          assertEquals(List.of(), target.list("1"));
          verify(auditDao).list(1L, sameOrg ? 10L : 11L);
        } else {
          assertThrows(ForbiddenException.class, () -> target.list("1"));
          verifyNoInteractions(auditDao);
        }
      }
    }
  }

}
