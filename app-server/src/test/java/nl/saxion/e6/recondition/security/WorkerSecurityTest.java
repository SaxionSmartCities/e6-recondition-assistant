package nl.saxion.e6.recondition.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.SecurityContext;
import java.lang.reflect.Field;
import java.util.Set;
import nl.saxion.e6.recondition.config.SecurityConfiguration;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

class WorkerSecurityTest {
  private void set(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }

  private WorkerIdentityConfiguration config() throws Exception {
    WorkerIdentityConfiguration config = new WorkerIdentityConfiguration();
    set(config, "audience", "worker-api");
    return config;
  }

  private JsonWebToken token() {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getName()).thenReturn("worker");
    when(token.getIssuer()).thenReturn("issuer");
    when(token.getSubject()).thenReturn("worker");
    return token;
  }

  private SecurityContext workerContext() {
    SecurityContext context = mock(SecurityContext.class);
    when(context.isUserInRole("service-worker")).thenReturn(true);
    return context;
  }

  @Test
  void matchingWorkerDoesNotReconcile() throws Exception {
    var config = config();
    var token = token();
    when(token.getGroups()).thenReturn(Set.of("service-worker"));
    when(token.getAudience()).thenReturn(Set.of("other", "worker-api"));
    var holder = new SecurityIdentityHolder();
    var coordinator = mock(IdentityReconciliationCoordinator.class);
    var factory = new SecurityIdentityFactory();
    set(factory, "token", token);
    set(factory, "workerConfiguration", config);
    set(factory, "securityIdentityHolder", holder);
    set(factory, "reconciliationCoordinator", coordinator);
    factory.createSecurityIdentity(workerContext());
    assertTrue(holder.getSecurityIdentity().isWorker());
    assertFalse(holder.getSecurityIdentity().isAnonymous());
    assertNull(holder.getSecurityIdentity().getRealUser());
    assertSame(token, holder.getSecurityIdentity().getPrincipal());
    verifyNoInteractions(coordinator);
  }

  @Test
  void missingOrWrongAudienceRejectsMatchingPrincipal() throws Exception {
    var config = config();
    var token = token();
    when(token.getGroups()).thenReturn(Set.of("service-worker"));
    var factory = new SecurityIdentityFactory();
    var coordinator = mock(IdentityReconciliationCoordinator.class);
    set(factory, "token", token);
    set(factory, "workerConfiguration", config);
    set(factory, "securityIdentityHolder", new SecurityIdentityHolder());
    set(factory, "reconciliationCoordinator", coordinator);
    var context = workerContext();
    assertThrows(ForbiddenException.class, () -> factory.createSecurityIdentity(context));
    when(token.getAudience()).thenReturn(Set.of("wrong"));
    assertThrows(ForbiddenException.class, () -> factory.createSecurityIdentity(context));
    set(config, "audience", null);
    assertThrows(ForbiddenException.class, () -> factory.createSecurityIdentity(context));
    set(config, "audience", " ");
    assertThrows(ForbiddenException.class, () -> factory.createSecurityIdentity(context));
    verifyNoInteractions(coordinator);
  }

  @Test
  void containerRoleWithoutWorkerGroupFailsClosed() throws Exception {
    var token = token();
    var factory = new SecurityIdentityFactory();
    var coordinator = mock(IdentityReconciliationCoordinator.class);
    set(factory, "token", token);
    set(factory, "workerConfiguration", config());
    set(factory, "securityIdentityHolder", new SecurityIdentityHolder());
    set(factory, "reconciliationCoordinator", coordinator);
    assertThrows(ForbiddenException.class, () -> factory.createSecurityIdentity(workerContext()));
    verifyNoInteractions(coordinator);
  }

  @Test
  void workerGroupWithoutContainerRoleFailsClosed() throws Exception {
    var token = token();
    when(token.getGroups()).thenReturn(Set.of("service-worker"));
    var factory = new SecurityIdentityFactory();
    var coordinator = mock(IdentityReconciliationCoordinator.class);
    set(factory, "token", token);
    set(factory, "securityIdentityHolder", new SecurityIdentityHolder());
    set(factory, "reconciliationCoordinator", coordinator);
    assertThrows(ForbiddenException.class, () -> factory.createSecurityIdentity(mock(SecurityContext.class)));
    verifyNoInteractions(coordinator);
  }

  @Test
  void filterDoesNotRestrictWorkerRequestsByPathOrMethod() throws Exception {
    var filter = new SecurityIdentityFilter();
    var factory = mock(SecurityIdentityFactory.class);
    set(filter, "securityIdentityFactory", factory);
    var context = mock(ContainerRequestContext.class);
    var securityContext = workerContext();
    when(context.getSecurityContext()).thenReturn(securityContext);
    filter.filter(context);
    verify(factory).createSecurityIdentity(securityContext);
    verify(context, never()).abortWith(any());
    verify(context, never()).getUriInfo();
    verify(context, never()).getMethod();
  }
}