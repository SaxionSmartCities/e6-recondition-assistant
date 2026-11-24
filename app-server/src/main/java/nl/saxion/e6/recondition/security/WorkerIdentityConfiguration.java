package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.Optional;
import java.util.Set;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.jwt.JsonWebToken;

@ApplicationScoped
public class WorkerIdentityConfiguration {
  @Inject
  @ConfigProperty(name = "nl.saxion.e6.recondition.security.worker.audience")
  private String audience;

  boolean hasRequiredAudience(JsonWebToken token) {
    Set<String> tokenAudience = token.getAudience();
    return audience != null && !audience.isBlank() && tokenAudience != null && tokenAudience.contains(audience);
  }
}
