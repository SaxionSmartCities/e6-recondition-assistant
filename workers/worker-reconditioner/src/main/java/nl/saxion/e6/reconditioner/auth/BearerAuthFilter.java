package nl.saxion.e6.reconditioner.auth;

import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.client.ClientRequestFilter;
import jakarta.ws.rs.core.HttpHeaders;
import java.io.IOException;
import java.util.Objects;

/**
 * Jakarta REST client filter that dynamically injects an OAuth2 Bearer token
 * retrieved from {@link KeycloakTokenService} into the Authorization HTTP header.
 */
public class BearerAuthFilter implements ClientRequestFilter {

  private final KeycloakTokenService tokenService;

  public BearerAuthFilter(KeycloakTokenService tokenService) {
    this.tokenService = Objects.requireNonNull(tokenService, "tokenService must not be null");
  }

  @Override
  public void filter(ClientRequestContext requestContext) throws IOException {
    String token = tokenService.getAccessToken();
    if (token != null && !token.isBlank()) {
      requestContext.getHeaders().putSingle(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }
  }
}
