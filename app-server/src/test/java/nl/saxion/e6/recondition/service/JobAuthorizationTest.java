package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import java.util.Set;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.filter.JobFilter;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobAuthorizationTest {
  @Mock SecurityIdentity identity;
  @Mock OrganizationDao organizations;
  @Mock nl.saxion.e6.recondition.repository.JobDao jobs;
  @InjectMocks JobAuthorization authorization;
  User user;

  @BeforeEach void setup() {
    user = new User();
    user.setId(7L);
    user.setStatus(UserStatusType.ACTIVE);
    var organization = new Organization();
    organization.setId(10L);
    user.setOrganization(organization);
    lenient().when(identity.getRealUser()).thenReturn(user);
  }

  @Test void rolesAndTenantScope() {
    user.setRoles(Set.of("operator"));
    var filter = new JobFilter();
    authorization.scope(filter, false);
    assertEquals(10L, filter.getOrganizationId());
    assertThrows(ForbiddenException.class, () -> authorization.scope(filter, true));
    filter.setOrganizationId(11L);
    assertThrows(ForbiddenException.class, () -> authorization.scope(filter, false));
    for (String role : Set.of("technician", "supervisor", "administrator")) {
      user.setRoles(Set.of(role));
      assertDoesNotThrow(() -> authorization.access(true));
    }
    user.setRoles(Set.of("administrator"));
    authorization.scope(filter, true);
    assertEquals(11L, filter.getOrganizationId());
  }

  @Test void startupOrganizationSelectionIsAuthorizedAndActive() {
    user.setRoles(Set.of("operator"));
    var own = user.getOrganization();
    own.setStatus(OrgStatusType.ACTIVE);
    when(organizations.find(10L)).thenReturn(Optional.of(own));
    assertSame(own, authorization.startOrganization(authorization.access(false), null));
    assertSame(own, authorization.startOrganization(user, 10L));
    assertThrows(ForbiddenException.class, () -> authorization.startOrganization(user, 11L));
    user.setRoles(Set.of("administrator"));
    assertThrows(jakarta.ws.rs.BadRequestException.class, () -> authorization.startOrganization(user, null));
    var other = new Organization();
    other.setId(11L);
    other.setStatus(OrgStatusType.ACTIVE);
    when(organizations.find(11L)).thenReturn(Optional.of(other));
    assertSame(other, authorization.startOrganization(user, 11L));
    other.setStatus(OrgStatusType.INACTIVE);
    assertThrows(jakarta.ws.rs.BadRequestException.class, () -> authorization.startOrganization(user, 11L));
    when(organizations.find(12L)).thenReturn(Optional.empty());
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> authorization.startOrganization(user, 12L));
  }

  @Test void rejectsAnonymousDisabledAndMissingOrganization() {
    user.setRoles(Set.of("operator"));
    when(identity.isAnonymous()).thenReturn(true);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
    when(identity.isAnonymous()).thenReturn(false);
    user.setStatus(UserStatusType.DISABLED);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
    user.setStatus(UserStatusType.ACTIVE);
    user.setOrganization(null);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
  }

  @Test void directAccessRequiresTrustedOrganizationEvenForAdmin() {
    user.setRoles(Set.of("operator"));
    var id = java.util.UUID.randomUUID();
    var job = mock(nl.saxion.e6.recondition.domain.entity.Job.class);
    when(jobs.find(id)).thenReturn(Optional.of(job));
    when(job.getOrganizationId()).thenReturn(10L, 11L);
    assertSame(user, authorization.authorizeJob(id.toString(), false));
    assertThrows(ForbiddenException.class, () -> authorization.authorizeJob(id.toString(), false));
    user.setRoles(Set.of("administrator"));
    assertSame(user, authorization.authorizeJob(id.toString(), true));
    when(jobs.find(id)).thenReturn(Optional.empty());
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> authorization.authorizeJob(id.toString(), true));
    assertThrows(jakarta.ws.rs.NotFoundException.class, () -> authorization.authorizeJob("job", true));
  }
}