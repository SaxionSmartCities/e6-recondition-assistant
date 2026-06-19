package nl.saxion.e6.recondition.domain.support;

import jakarta.enterprise.context.RequestScoped;

/**
 * Helper class to obtain a (request-scoped) security identity inside an entity listener. Retrieve
 * with: CDI.current().select(JpaInjectHelper.class).get();
 *
 * <p>Not used currently.
 */
@RequestScoped
public class JpaInjectHelper {
  //  @Inject private SecurityIdentity securityIdentity;
  //
  //  public SecurityIdentity getSecurityIdentity() {
  //    return securityIdentity;
  //  }
}
