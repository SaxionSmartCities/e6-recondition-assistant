package nl.saxion.e6.reconditioner.auth;

import com.nimbusds.oauth2.sdk.ClientCredentialsGrant;
import com.nimbusds.oauth2.sdk.TokenRequest;
import com.nimbusds.oauth2.sdk.TokenResponse;
import com.nimbusds.oauth2.sdk.auth.ClientSecretPost;
import com.nimbusds.oauth2.sdk.auth.Secret;
import com.nimbusds.oauth2.sdk.id.ClientID;
import com.nimbusds.oauth2.sdk.token.AccessToken;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.ConfigProvider;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Service responsible for retrieving, caching, and proactively refreshing
 * OAuth2 access tokens using the client_credentials grant.
 */
@ApplicationScoped
public class OAuthTokenService {

  private static final Logger logger = LoggerFactory.getLogger(OAuthTokenService.class);
  private static final long DEFAULT_SAFETY_MARGIN_SECONDS = 60L;

  private final String authServerUrl;
  private final String realm;
  private final String clientId;
  private final String clientSecret;
  private final long safetyMarginSeconds;
  private final Clock clock;

  private String cachedAccessToken;
  private Instant cachedExpiryInstant;


  public OAuthTokenService() {
    this(
        ConfigProvider.getConfig().getOptionalValue("oauth.auth-server-url", String.class)
            .orElse("https://idm.data-ai-lab.nl"),
        ConfigProvider.getConfig().getOptionalValue("oauth.realm", String.class).orElse("recaf"),
        ConfigProvider.getConfig().getOptionalValue("oauth.client-id", String.class)
            .orElse("worker-reconditioner-client"),
        ConfigProvider.getConfig().getOptionalValue("oauth.client-secret", String.class));
  }

  @Inject
  public OAuthTokenService(
      @ConfigProperty(name = "oauth.auth-server-url", defaultValue = "https://idm.data-ai-lab.nl")
          String authServerUrl,
      @ConfigProperty(name = "oauth.realm", defaultValue = "recaf") String realm,
      @ConfigProperty(name = "oauth.client-id", defaultValue = "worker-reconditioner-client")
          String clientId,
      @ConfigProperty(name = "oauth.client-secret") Optional<String> clientSecret) {
    this(
        authServerUrl,
        realm,
        clientId,
        clientSecret.orElse(""),
        DEFAULT_SAFETY_MARGIN_SECONDS,
        Clock.systemUTC());
  }

  // For testing only
  OAuthTokenService(
      String authServerUrl,
      String realm,
      String clientId,
      String clientSecret,
      long safetyMarginSeconds,
      Clock clock) {
    this.authServerUrl = Objects.requireNonNull(authServerUrl, "authServerUrl must not be null");
    this.realm = Objects.requireNonNull(realm, "realm must not be null");
    this.clientId = Objects.requireNonNull(clientId, "clientId must not be null");
    this.clientSecret = clientSecret != null ? clientSecret : "";
    this.safetyMarginSeconds = safetyMarginSeconds;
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

    logger.info("Fetching new OAuth access token for client: {}", clientId);
    AccessToken accessToken = requestToken();
    if (accessToken == null || accessToken.getValue() == null || accessToken.getValue().isBlank()) {
      throw new IllegalStateException("Failed to obtain a valid OAuth access token");
    }

    long expiresIn = accessToken.getLifetime() > 0 ? accessToken.getLifetime() : 300L;
    long validDuration = Math.max(0L, expiresIn - safetyMarginSeconds);

    this.cachedAccessToken = accessToken.getValue();
    this.cachedExpiryInstant = now.plusSeconds(validDuration);

    logger.debug("Acquired new OAuth access token, expires in {}s (effective cache: {}s)", expiresIn, validDuration);
    return cachedAccessToken;
  }

  private AccessToken requestToken() {
    if (clientSecret.isBlank()) {
      throw new IllegalStateException("OAuth client secret is required for client credentials");
    }
    try {
      URI endpoint = URI.create(buildTokenEndpoint());
      ClientID id = new ClientID(clientId);
      TokenRequest request = new TokenRequest(endpoint,
          new ClientSecretPost(id, new Secret(clientSecret)), new ClientCredentialsGrant());
      TokenResponse response = TokenResponse.parse(request.toHTTPRequest().send());
      if (!response.indicatesSuccess()) {
        throw new IllegalStateException("OAuth token request failed: "
            + response.toErrorResponse().getErrorObject().getCode());
      }
      return response.toSuccessResponse().getTokens().getAccessToken();
    } catch (IllegalStateException e) {
      throw e;
    } catch (Exception e) {
      logger.error("Exception during OAuth token request: {}", e.getMessage(), e);
      throw new IllegalStateException("Exception connecting to OAuth token endpoint: " + e.getMessage(), e);
    }
  }

  public String buildTokenEndpoint() {
    String baseUrl = authServerUrl.endsWith("/") ? authServerUrl.substring(0, authServerUrl.length() - 1) : authServerUrl;
    return String.format("%s/realms/%s/protocol/openid-connect/token", baseUrl, realm);
  }

}
