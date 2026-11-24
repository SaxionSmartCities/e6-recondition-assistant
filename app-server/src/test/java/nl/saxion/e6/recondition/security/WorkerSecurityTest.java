package nl.saxion.e6.recondition.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.SecurityContext;
import jakarta.ws.rs.core.UriInfo;
import java.lang.reflect.Field;
import java.util.Optional;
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
    set(config, "audience", Optional.of("worker-api"));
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
    set(config, "audience", Optional.empty());
    assertThrows(ForbiddenException.class, () -> factory.createSecurityIdentity(context));
    set(config, "audience", Optional.of(" "));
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
  void workerIsLimitedToExactGetEndpoint() throws Exception {
    var holder = new SecurityIdentityHolder();
    holder.setSecurityIdentity(new WorkerSecurityIdentity(token()));
    var filter = new SecurityIdentityFilter();
    set(filter, "securityIdentityHolder", holder);
    set(filter, "securityIdentityFactory", mock(SecurityIdentityFactory.class));
    var context = mock(ContainerRequestContext.class);
    var uri = mock(UriInfo.class);
    when(context.getUriInfo()).thenReturn(uri);
    when(context.getMethod()).thenReturn("GET");
    when(uri.getPath(false)).thenReturn("deviceTypes/123/effective-configuration");
    filter.filter(context);
    verify(context, never()).abortWith(any());
    when(uri.getPath(false)).thenReturn("worker/jobs/123/effective-configuration");
    filter.filter(context);
    verify(context).abortWith(any());
    reset(context);
    when(context.getUriInfo()).thenReturn(uri);
    when(context.getMethod()).thenReturn("GET");
    when(uri.getPath(false)).thenReturn("deviceTypes/123%2Fother/effective-configuration");
    filter.filter(context);
    verify(context).abortWith(any());
    reset(context);
    when(context.getUriInfo()).thenReturn(uri);
    when(uri.getPath(false)).thenReturn("deviceTypes/123/effective-configuration");
    when(context.getMethod()).thenReturn("POST");
    filter.filter(context);
    verify(context).abortWith(any());
    reset(context);
    when(context.getUriInfo()).thenReturn(uri);
    when(context.getMethod()).thenReturn("GET");
    for (String path : new String[] {
        "deviceTypes//effective-configuration",
        "deviceTypes/123;param/effective-configuration",
        "deviceTypes/123/effective-configuration/extra",
        "deviceTypes/123/other/effective-configuration"}) {
      when(uri.getPath(false)).thenReturn(path);
      filter.filter(context);
    }
    verify(context, times(4)).abortWith(any());
  }
}