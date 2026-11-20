package nl.saxion.e6.reconditioner.auth;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.core.Form;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.eclipse.microprofile.config.ConfigProvider;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service responsible for retrieving, caching, and proactively refreshing
 * Keycloak OAuth2 access tokens using the client_credentials grant.
 */
@ApplicationScoped
public class KeycloakTokenService {

  private static final Logger logger = LoggerFactory.getLogger(KeycloakTokenService.class);
  private static final long DEFAULT_SAFETY_MARGIN_SECONDS = 60L;

  private final String authServerUrl;
  private final String realm;
  private final String clientId;
  private final String clientSecret;
  private final long safetyMarginSeconds;
  private final Client httpClient;
  private final Clock clock;

  private String cachedAccessToken;
  private Instant cachedExpiryInstant;

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record TokenResponse(
      @JsonProperty("access_token") String accessToken,
      @JsonProperty("expires_in") Long expiresIn,
      @JsonProperty("token_type") String tokenType) {}

  public KeycloakTokenService() {
    this(
        ConfigProvider.getConfig().getOptionalValue("keycloak.auth-server-url", String.class)
            .orElse("https://idm.data-ai-lab.nl"),
        ConfigProvider.getConfig().getOptionalValue("keycloak.realm", String.class).orElse("recaf"),
        ConfigProvider.getConfig().getOptionalValue("keycloak.client-id", String.class)
            .orElse("worker-reconditioner-client"),
        ConfigProvider.getConfig().getOptionalValue("keycloak.client-secret", String.class));
  }

  @Inject
  public KeycloakTokenService(
      @ConfigProperty(name = "keycloak.auth-server-url", defaultValue = "https://idm.data-ai-lab.nl")
          String authServerUrl,
      @ConfigProperty(name = "keycloak.realm", defaultValue = "recaf") String realm,
      @ConfigProperty(name = "keycloak.client-id", defaultValue = "worker-reconditioner-client")
          String clientId,
      @ConfigProperty(name = "keycloak.client-secret") Optional<String> clientSecret) {
    this(
        authServerUrl,
        realm,
        clientId,
        clientSecret.orElse(""),
        DEFAULT_SAFETY_MARGIN_SECONDS,
        ClientBuilder.newClient(),
        Clock.systemUTC());
  }

  public KeycloakTokenService(
      String authServerUrl,
      String realm,
      String clientId,
      String clientSecret,
      long safetyMarginSeconds,
      Client httpClient,
      Clock clock) {
    this.authServerUrl = Objects.requireNonNull(authServerUrl, "authServerUrl must not be null");
    this.realm = Objects.requireNonNull(realm, "realm must not be null");
    this.clientId = Objects.requireNonNull(clientId, "clientId must not be null");
    this.clientSecret = clientSecret != null ? clientSecret : "";
    this.safetyMarginSeconds = safetyMarginSeconds;
    this.httpClient = Objects.requireNonNull(httpClient, "httpClient must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  /**
   * Retrieves a valid OAuth2 Bearer access token, refreshing if necessary.
   *
   * @return active access token
   */
  public synchronized String getAccessToken() {
    Instant now = clock.instant();
    if (cachedAccessToken != null && cachedExpiryInstant != null && now.isBefore(cachedExpiryInstant)) {
      return cachedAccessToken;
    }

    logger.info("Fetching new Keycloak access token for client: {}", clientId);
    TokenResponse tokenResponse = requestToken();
    if (tokenResponse == null || tokenResponse.accessToken() == null || tokenResponse.accessToken().isBlank()) {
      throw new IllegalStateException("Failed to obtain a valid access token from Keycloak");
    }

    long expiresIn = tokenResponse.expiresIn() != null ? tokenResponse.expiresIn() : 300L;
    long validDuration = Math.max(5L, expiresIn - safetyMarginSeconds);

    this.cachedAccessToken = tokenResponse.accessToken();
    this.cachedExpiryInstant = now.plusSeconds(validDuration);

    logger.debug("Acquired new Keycloak access token, expires in {}s (effective cache: {}s)", expiresIn, validDuration);
    return cachedAccessToken;
  }

  private TokenResponse requestToken() {
    String tokenEndpoint = buildTokenEndpoint();
    Form form = new Form()
        .param("grant_type", "client_credentials")
        .param("client_id", clientId);

    if (!clientSecret.isBlank()) {
      form.param("client_secret", clientSecret);
    }

    try (Response response = httpClient.target(tokenEndpoint)
        .request(MediaType.APPLICATION_JSON_TYPE)
        .post(Entity.form(form))) {

      if (response.getStatusInfo().getFamily() != Response.Status.Family.SUCCESSFUL) {
        String errorBody = response.readEntity(String.class);
        logger.error("Keycloak token request failed with status {}: {}", response.getStatus(), errorBody);
        throw new IllegalStateException("Keycloak token request failed with HTTP " + response.getStatus() + ": " + errorBody);
      }

      return response.readEntity(TokenResponse.class);
    } catch (IllegalStateException e) {
      throw e;
    } catch (Exception e) {
      logger.error("Exception during Keycloak token request: {}", e.getMessage(), e);
      throw new IllegalStateException("Exception connecting to Keycloak token endpoint: " + e.getMessage(), e);
    }
  }

  public String buildTokenEndpoint() {
    String baseUrl = authServerUrl.endsWith("/") ? authServerUrl.substring(0, authServerUrl.length() - 1) : authServerUrl;
    return String.format("%s/realms/%s/protocol/openid-connect/token", baseUrl, realm);
  }

}
