package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import java.util.Optional;
import java.util.Set;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.repository.UserDao;
import nl.saxion.e6.recondition.security.KeycloakJwtUserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JobAuthorizationTest {
  private final JobAuthorization authorization = new JobAuthorization();
  private User user;
  private User tokenUser;
  private Job job;

  @BeforeEach void setup() {
    authorization.identity = mock(SecurityIdentity.class);
    authorization.tokenMapper = mock(KeycloakJwtUserMapper.class);
    authorization.users = mock(UserDao.class);
    var token = mock(JsonWebToken.class);
    var org = new Organization(); org.setId(10L); org.setManagedId("org"); org.setStatus(OrgStatusType.ACTIVE);
    user = new User(); user.setId(7L); user.setStatus(UserStatusType.ACTIVE); user.setOrganization(org); user.setRoles(Set.of("operator"));
    tokenUser = new User(); tokenUser.setIssuer("issuer"); tokenUser.setSubject("subject"); tokenUser.setOrganization(org); tokenUser.setRoles(Set.of("operator"));
    when(authorization.identity.getToken()).thenReturn(token);
    when(authorization.identity.getRealUser()).thenReturn(user);
    when(authorization.tokenMapper.mapToUser(token)).thenReturn(tokenUser);
    when(authorization.users.findByIssuerSubject(anyString(), anyString(), anyString())).thenReturn(Optional.of(user));
    job = mock(Job.class); when(job.getOrganizationId()).thenReturn(10L);
  }

  @Test void verifiesCurrentMembershipAndRole() {
    assertSame(user, authorization.access(false));
    user.setOrganization(null);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
    var foreign = new Organization(); foreign.setId(11L); foreign.setManagedId("foreign"); foreign.setStatus(OrgStatusType.ACTIVE);
    user.setOrganization(foreign);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
    user.setOrganization(tokenUser.getOrganization()); user.getOrganization().setStatus(OrgStatusType.INACTIVE);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
  }

  @Test void readsAcrossOrganizationsOnlyForVerifiedAdministratorAndNeverWritesThere() {
    when(job.getOrganizationId()).thenReturn(11L);
    assertThrows(ForbiddenException.class, () -> authorization.authorizeOwner(user, job));
    user.setRoles(Set.of("administrator", "operator"));
    assertThrows(ForbiddenException.class, () -> authorization.authorizeOwner(user, job));
    tokenUser.setRoles(Set.of("administrator"));
    authorization.authorizeOwner(user, job);
    assertThrows(ForbiddenException.class, () -> authorization.authorizeMutation(user, job));
  }

  @Test void evidenceWritesRequireAssignmentOrElevatedRole() {
    when(job.getOperatorId()).thenReturn(8L);
    assertThrows(ForbiddenException.class, () -> authorization.authorizeEvidence(user, job));
    user.setRoles(Set.of("technician")); tokenUser.setRoles(Set.of("technician"));
    authorization.authorizeEvidence(user, job);
    when(job.getOrganizationId()).thenReturn(11L);
    assertThrows(ForbiddenException.class, () -> authorization.authorizeEvidence(user, job));
  }

  @Test void workerRequiresAuthenticatedBoundedIdentity() {
    var token = authorization.identity.getToken();
    assertThrows(ForbiddenException.class, () -> authorization.worker());
    when(authorization.identity.isWorker()).thenReturn(true);
    when(token.getIssuer()).thenReturn("issuer");
    assertThrows(ForbiddenException.class, () -> authorization.worker());
    when(token.getSubject()).thenReturn("worker");
    assertSame(token, authorization.worker());
    when(authorization.identity.isAnonymous()).thenReturn(true);
    assertThrows(ForbiddenException.class, () -> authorization.worker());
  }
}
