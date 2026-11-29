package nl.saxion.e6.recondition.domain.support;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import nl.saxion.e6.recondition.security.SecurityIdentity;

/**
 * Helper class to obtain a (request-scoped) security identity inside an entity listener. Retrieve
 * with: CDI.current().select(JpaInjectHelper.class).get();
 */
@RequestScoped
public class JpaInjectHelper {
  @Inject private SecurityIdentity securityIdentity;

  public SecurityIdentity getSecurityIdentity() {
    return securityIdentity;
  }
}
