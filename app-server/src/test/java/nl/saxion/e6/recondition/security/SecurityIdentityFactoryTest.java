package nl.saxion.e6.recondition.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.core.SecurityContext;
import java.lang.reflect.Field;
import java.util.Set;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SecurityIdentityFactoryTest {

  private SecurityIdentityFactory factory;
  private JsonWebToken token;
  private IdentityReconciliationCoordinator coordinator;
  private SecurityIdentityHolder securityIdentityHolder;
  private SecurityContext securityContext;

  @BeforeEach
  void setUp() throws Exception {
    factory = new SecurityIdentityFactory();
    token = mock(JsonWebToken.class);
    coordinator = mock(IdentityReconciliationCoordinator.class);
    securityIdentityHolder = new SecurityIdentityHolder();
    securityContext = mock(SecurityContext.class);

    setField(factory, "token", token);
    setField(factory, "reconciliationCoordinator", coordinator);
    setField(factory, "securityIdentityHolder", securityIdentityHolder);
    setField(factory, "workerConfiguration", new WorkerIdentityConfiguration());
  }

  private void setField(Object target, String fieldName, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(fieldName);
    field.setAccessible(true);
    field.set(target, value);
  }

  @Test
  void testCreateSecurityIdentity_AnonymousWhenTokenIsNull() throws Exception {
    setField(factory, "token", null);
    factory.createSecurityIdentity(securityContext);

    SecurityIdentity identity = securityIdentityHolder.getSecurityIdentity();
    assertTrue(identity.isAnonymous());
    assertEquals(AnonymousSecurityIdentity.INSTANCE, identity);
    verifyNoInteractions(coordinator);
    verifyNoInteractions(securityContext);
  }

  @Test
  void testCreateSecurityIdentity_AnonymousWhenTokenNameIsAnonymous() {
    when(token.getName()).thenReturn("anonymous");
    factory.createSecurityIdentity(securityContext);

    SecurityIdentity identity = securityIdentityHolder.getSecurityIdentity();
    assertTrue(identity.isAnonymous());
    assertEquals(AnonymousSecurityIdentity.INSTANCE, identity);
    verifyNoInteractions(coordinator);
  }

  @Test
  void testCreateSecurityIdentity_AnonymousWhenTokenNameIsNull() {
    when(token.getName()).thenReturn(null);
    factory.createSecurityIdentity(securityContext);

    assertSame(AnonymousSecurityIdentity.INSTANCE, securityIdentityHolder.getSecurityIdentity());
    verifyNoInteractions(coordinator);
  }

  @Test
  void testCreateSecurityIdentity_UsesReconciledUser() {
    User tokenUser = user(UserStatusType.DISABLED, OrgStatusType.INACTIVE);
    User dbUser = user(UserStatusType.ACTIVE, OrgStatusType.ACTIVE);
    dbUser.setId(10L);
    prepareReconciliation(tokenUser, dbUser);

    factory.createSecurityIdentity(securityContext);

    SecurityIdentity identity = securityIdentityHolder.getSecurityIdentity();
    assertFalse(identity.isAnonymous());
    assertSame(dbUser, identity.getRealUser());
    assertSame(token, identity.getToken());
    verify(coordinator).reconcile(token);
    verify(securityContext).isUserInRole("service-worker");
  }

  @Test
  void testCreateSecurityIdentity_DisabledReconciledUser_DoesNotInstallIdentity() {
    User tokenUser = user(UserStatusType.ACTIVE, OrgStatusType.ACTIVE);
    User dbUser = user(UserStatusType.DISABLED, OrgStatusType.ACTIVE);
    prepareReconciliation(tokenUser, dbUser);

    assertThrows(ForbiddenException.class, () -> factory.createSecurityIdentity(securityContext));

    verify(coordinator).reconcile(token);
    assertSame(AnonymousSecurityIdentity.INSTANCE, securityIdentityHolder.getSecurityIdentity());
  }

  @Test
  void testCreateSecurityIdentity_InactiveReconciledOrganization_DoesNotInstallIdentity() {
    User tokenUser = user(UserStatusType.ACTIVE, OrgStatusType.ACTIVE);
    User dbUser = user(UserStatusType.ACTIVE, OrgStatusType.INACTIVE);
    prepareReconciliation(tokenUser, dbUser);

    assertThrows(ForbiddenException.class, () -> factory.createSecurityIdentity(securityContext));

    verify(coordinator).reconcile(token);
    assertSame(AnonymousSecurityIdentity.INSTANCE, securityIdentityHolder.getSecurityIdentity());
  }

  private void prepareReconciliation(User tokenUser, User dbUser) {
    when(token.getName()).thenReturn("user-123");
    when(coordinator.reconcile(token)).thenReturn(dbUser);
  }

  private User user(UserStatusType userStatus, OrgStatusType orgStatus) {
    Organization organization = new Organization();
    organization.setManagedId("external");
    organization.setCode("code");
    organization.setStatus(orgStatus);
    User user = new User();
    user.setIssuer("https://auth.example.com");
    user.setSubject("user-123");
    user.setRoles(Set.of("operator"));
    user.setStatus(userStatus);
    user.setOrganization(organization);
    return user;
  }
}
