package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.transaction.TransactionalException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.core.SecurityContext;
import java.util.Optional;
import java.util.Set;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.exceptions.InvalidTokenClaimsException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.jwt.JsonWebToken;

@RequestScoped
public class SecurityIdentityFactory {

  @SuppressWarnings("CdiInjectionPointsInspection")
  @Inject private JsonWebToken token;
  @Inject private IdentityReconciliationCoordinator reconciliationCoordinator;
  @Inject private SecurityIdentityHolder securityIdentityHolder;
  @Inject private WorkerIdentityConfiguration workerConfiguration;
  @Inject
  @ConfigProperty(name = "nl.saxion.e6.recondition.security.human.audience")
  private Optional<String> humanAudience;

  public void createSecurityIdentity(SecurityContext securityContext) {
    if (token == null || token.getName() == null || "anonymous".equals(token.getName())) {
      securityIdentityHolder.setSecurityIdentity(AnonymousSecurityIdentity.INSTANCE);
      return;
    }

    boolean workerRole = securityContext != null && securityContext.isUserInRole("service-worker");
    boolean workerGroup = token.getGroups() != null && token.getGroups().contains("service-worker");
    if (workerRole != workerGroup) {
      throw new ForbiddenException("Worker role and token group do not match");
    }
    if (workerRole) {
      if (!workerConfiguration.hasRequiredAudience(token)) {
        throw new ForbiddenException("Worker audience is invalid or not configured");
      }
      securityIdentityHolder.setSecurityIdentity(new WorkerSecurityIdentity(token));
      return;
    }

    Set<String> audiences;
    try {
      audiences = token.getAudience();
    } catch (ClassCastException e) {
      throw new InvalidTokenClaimsException("Malformed audience claim");
    }
    if (humanAudience.isEmpty() || humanAudience.get().isBlank()
        || audiences == null || !audiences.contains(humanAudience.get())) {
      throw new InvalidTokenClaimsException("Human audience is invalid or not configured");
    }

    User authenticatedUser;
    try {
      authenticatedUser = reconciliationCoordinator.reconcile(token);
    } catch (TransactionalException e) {
      for (Throwable cause = e.getCause(); cause != null && cause != cause.getCause();
          cause = cause.getCause()) {
        if (cause instanceof InvalidTokenClaimsException invalidClaims) {
          throw invalidClaims;
        }
      }
      throw e;
    }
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
