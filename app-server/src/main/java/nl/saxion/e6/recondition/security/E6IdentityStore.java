package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.identitystore.CredentialValidationResult;
import jakarta.security.enterprise.identitystore.IdentityStore;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;
import nl.saxion.e6.recondition.config.SecurityConfiguration;
import nl.saxion.e6.recondition.domain.RoleType;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.slf4j.Logger;

@RequestScoped
public class E6IdentityStore implements IdentityStore {
  @Inject private Logger logger;
  @Inject private SecurityConfiguration securityConfiguration;
  @Inject private JsonWebToken token;

  @Override
  public Set<ValidationType> validationTypes() {
    return EnumSet.of(ValidationType.PROVIDE_GROUPS);
  }

  @Override
  public Set<String> getCallerGroups(CredentialValidationResult result) {
    logger.debug("IdentityStore is called");
    if (token == null || token.getName() == null) {
      return Set.of();
    }

    Set<String> groups = new LinkedHashSet<>();
    String email = token.getClaim("email");

    // Assign roles purely based on token claims and server configuration
    if (email != null && Arrays.asList(securityConfiguration.getAdmins()).contains(email)) {
      groups.add(RoleType.ADMINISTRATOR.name());
    } else {
      groups.add(RoleType.OPERATOR.name());
    }

    return groups;
  }
}
