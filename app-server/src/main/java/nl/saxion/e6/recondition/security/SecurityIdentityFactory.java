package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ForbiddenException;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import org.eclipse.microprofile.jwt.JsonWebToken;

@RequestScoped
public class SecurityIdentityFactory {

  @Inject private JsonWebToken token;
  @Inject private IdentityReconciliationCoordinator reconciliationCoordinator;
  @Inject private SecurityIdentityHolder securityIdentityHolder;

  public void createSecurityIdentity() {
    if (token == null || token.getName() == null || "anonymous".equals(token.getName())) {
      securityIdentityHolder.setSecurityIdentity(AnonymousSecurityIdentity.INSTANCE);
      return;
    }

    User authenticatedUser = reconciliationCoordinator.reconcile(token);
    if (authenticatedUser.getStatus() == UserStatusType.DISABLED) {
      throw new ForbiddenException("User is disabled");
    }
    if (authenticatedUser.getOrganization().getStatus() == OrgStatusType.INACTIVE) {
      throw new ForbiddenException("Organization is disabled");
    }

    AppSecurityIdentity identity = new AppSecurityIdentity(token, authenticatedUser);
    securityIdentityHolder.setSecurityIdentity(identity);
  }
}
