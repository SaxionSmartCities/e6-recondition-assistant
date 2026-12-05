package nl.saxion.e6.recondition.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.RequestContextController;
import jakarta.inject.Inject;
import java.security.Principal;
import org.jboss.weld.environment.se.Weld;
import org.junit.jupiter.api.Test;

class SecurityIdentityHolderCdiTest {
  @ApplicationScoped
  public static class Consumer {
    @Inject SecurityIdentity identity;

    String name() {
      return identity.getPrincipal().getName();
    }
  }

  @Test
  void applicationScopedConsumerUsesCurrentRequestIdentity() {
    try (var container =
        new Weld()
            .disableDiscovery()
            .addBeanClasses(SecurityIdentityHolder.class, Consumer.class)
            .initialize()) {
      var requests = container.select(RequestContextController.class).get();
      requests.activate();
      var first = mock(SecurityIdentity.class);
      when(first.getPrincipal()).thenReturn((Principal) () -> "first");
      container.select(SecurityIdentityHolder.class).get().setSecurityIdentity(first);
      var consumer = container.select(Consumer.class).get();
      assertEquals("first", consumer.name());
      requests.deactivate();

      requests.activate();
      var second = mock(SecurityIdentity.class);
      when(second.getPrincipal()).thenReturn((Principal) () -> "second");
      container.select(SecurityIdentityHolder.class).get().setSecurityIdentity(second);
      assertEquals("second", consumer.name());
      requests.deactivate();
    }
  }
}