package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import jakarta.enterprise.context.RequestScoped;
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

  @Test void authorizationIsRequestScoped() {
    assertTrue(JobAuthorization.class.isAnnotationPresent(RequestScoped.class));
  }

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

  @Test void rejectsAnonymousAndWorkerIdentitiesForUserAccess() {
    when(authorization.identity.isAnonymous()).thenReturn(true);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
    when(authorization.identity.isAnonymous()).thenReturn(false);
    when(authorization.identity.isWorker()).thenReturn(true);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
  }

  @Test void requiresMatchingPersistedAndTokenRolesForEachAccessLevel() {
    for (String role : Set.of("operator", "technician", "supervisor", "administrator")) {
      user.setRoles(Set.of(role.toUpperCase(java.util.Locale.ROOT)));
      tokenUser.setRoles(Set.of(role));
      assertSame(user, authorization.access(false), role);
      if (role.equals("operator")) {
        assertThrows(ForbiddenException.class, () -> authorization.access(true), role);
      } else {
        assertSame(user, authorization.access(true), role);
      }
      tokenUser.setRoles(Set.of());
      assertThrows(ForbiddenException.class, () -> authorization.access(false), role);
      user.setRoles(Set.of());
      tokenUser.setRoles(Set.of(role));
      assertThrows(ForbiddenException.class, () -> authorization.access(false), role);
    }
    user.setRoles(Set.of("operator"));
    tokenUser.setRoles(Set.of("technician"));
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
  }

  @Test void rejectsDisabledOrDifferentPersistedUser() {
    user.setStatus(UserStatusType.DISABLED);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
    user.setStatus(UserStatusType.ACTIVE);
    User other = new User(); other.setId(8L);
    when(authorization.identity.getRealUser()).thenReturn(other);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
    when(authorization.identity.getRealUser()).thenReturn(user);
    when(authorization.users.findByIssuerSubject(anyString(), anyString(), anyString())).thenReturn(Optional.empty());
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
  }

  @Test void rejectsMissingOrUnverifiedTokenOrganization() {
    var tokenOrganization = new Organization(); tokenOrganization.setManagedId("org");
    tokenUser.setOrganization(tokenOrganization);
    assertSame(user, authorization.access(false));
    tokenOrganization.setManagedId(null);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
    tokenOrganization.setManagedId("other");
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
    tokenUser.setOrganization(null);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
  }

  @Test void rechecksChangedClaimsAndMembershipOnEveryAccess() {
    user.setRoles(Set.of("operator", "administrator"));
    tokenUser.setRoles(Set.of("operator", "administrator"));
    when(job.getOrganizationId()).thenReturn(11L);
    authorization.authorizeOwner(authorization.access(false), job);
    tokenUser.setRoles(Set.of("operator"));
    assertThrows(ForbiddenException.class, () -> authorization.authorizeOwner(authorization.access(false), job));
    var changedOrganization = new Organization(); changedOrganization.setManagedId("other");
    tokenUser.setOrganization(changedOrganization);
    assertThrows(ForbiddenException.class, () -> authorization.access(false));
    tokenUser.setOrganization(null);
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
    assertThrows(ForbiddenException.class, () -> authorization.authorizeAssigned(user, job));
    assertThrows(ForbiddenException.class, () -> authorization.authorizeEvidence(user, job));
    when(job.getOrganizationId()).thenReturn(10L);
    when(job.getOperatorId()).thenReturn(user.getId());
    assertDoesNotThrow(() -> authorization.authorizeMutation(user, job));
    assertDoesNotThrow(() -> authorization.authorizeAssigned(user, job));
    assertDoesNotThrow(() -> authorization.authorizeEvidence(user, job));
  }

  @Test void evidenceWritesRequireAssignmentOrElevatedRole() {
    when(job.getOperatorId()).thenReturn(8L);
    assertThrows(ForbiddenException.class, () -> authorization.authorizeEvidence(user, job));
    user.setRoles(Set.of("technician")); tokenUser.setRoles(Set.of("technician"));
    authorization.authorizeEvidence(user, job);
    when(job.getOrganizationId()).thenReturn(11L);
    assertThrows(ForbiddenException.class, () -> authorization.authorizeEvidence(user, job));
  }

  @Test void holdRequiresAssignmentOrVerifiedSameOrganizationTechnician() {
    when(job.getOperatorId()).thenReturn(8L);
    assertThrows(ForbiddenException.class, () -> authorization.authorizeHold(user, job));
    when(job.getOperatorId()).thenReturn(7L);
    authorization.authorizeHold(user, job);
    when(job.getOperatorId()).thenReturn(8L);
    for (String role : Set.of("technician", "supervisor", "administrator")) {
      user.setRoles(Set.of(role)); tokenUser.setRoles(Set.of(role));
      authorization.authorizeHold(user, job);
      tokenUser.setRoles(Set.of("operator"));
      assertThrows(ForbiddenException.class, () -> authorization.authorizeHold(user, job));
      tokenUser.setRoles(Set.of(role));
      when(job.getOrganizationId()).thenReturn(11L);
      assertThrows(ForbiddenException.class, () -> authorization.authorizeHold(user, job));
      when(job.getOrganizationId()).thenReturn(10L);
    }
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
