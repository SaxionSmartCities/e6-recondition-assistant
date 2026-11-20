package nl.saxion.e6.reconditioner.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.client.Invocation;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KeycloakTokenServiceTest {

  @Mock private Client httpClient;
  @Mock private WebTarget webTarget;
  @Mock private Invocation.Builder requestBuilder;
  @Mock private Response response;

  private final Instant baseTime = Instant.parse("2026-01-01T12:00:00Z");

  @BeforeEach
  void setUp() {
    when(httpClient.target(anyString())).thenReturn(webTarget);
    when(webTarget.request(any(MediaType.class))).thenReturn(requestBuilder);
    when(requestBuilder.post(any(Entity.class))).thenReturn(response);
  }

  @Test
  void testGetAccessToken_SuccessInitialFetch() {
    when(response.getStatusInfo()).thenReturn(Response.Status.OK);
    when(response.readEntity(KeycloakTokenService.TokenResponse.class))
        .thenReturn(new KeycloakTokenService.TokenResponse("token-123", 300L, "Bearer"));

    Clock fixedClock = Clock.fixed(baseTime, ZoneOffset.UTC);
    KeycloakTokenService service =
        new KeycloakTokenService("https://keycloak.example.com", "myrealm", "myclient", "mysecret", 60L, httpClient, fixedClock);

    String token = service.getAccessToken();

    assertEquals("token-123", token);
    verify(httpClient, times(1)).target("https://keycloak.example.com/realms/myrealm/protocol/openid-connect/token");
  }

  @Test
  void testGetAccessToken_ReusesCachedToken() {
    when(response.getStatusInfo()).thenReturn(Response.Status.OK);
    when(response.readEntity(KeycloakTokenService.TokenResponse.class))
        .thenReturn(new KeycloakTokenService.TokenResponse("token-123", 300L, "Bearer"));

    Clock fixedClock = Clock.fixed(baseTime, ZoneOffset.UTC);
    KeycloakTokenService service =
        new KeycloakTokenService("https://keycloak.example.com", "myrealm", "myclient", "mysecret", 60L, httpClient, fixedClock);

    String token1 = service.getAccessToken();
    String token2 = service.getAccessToken();

    assertEquals("token-123", token1);
    assertEquals("token-123", token2);
    verify(httpClient, times(1)).target(anyString());
  }

  @Test
  void testGetAccessToken_RefreshesWhenExpired() {
    when(response.getStatusInfo()).thenReturn(Response.Status.OK);
    when(response.readEntity(KeycloakTokenService.TokenResponse.class))
        .thenReturn(new KeycloakTokenService.TokenResponse("token-1", 100L, "Bearer"))
        .thenReturn(new KeycloakTokenService.TokenResponse("token-2", 100L, "Bearer"));

    MutableClock clock = new MutableClock(baseTime);
    KeycloakTokenService service =
        new KeycloakTokenService("https://keycloak.example.com/", "myrealm", "myclient", "", 30L, httpClient, clock);

    String token1 = service.getAccessToken();
    assertEquals("token-1", token1);

    // Advance clock past expiration (100 - 30 = 70s validity)
    clock.setInstant(baseTime.plusSeconds(80));

    String token2 = service.getAccessToken();
    assertEquals("token-2", token2);

    verify(httpClient, times(2)).target("https://keycloak.example.com/realms/myrealm/protocol/openid-connect/token");
  }

  @Test
  void testGetAccessToken_HttpError() {
    when(response.getStatusInfo()).thenReturn(Response.Status.UNAUTHORIZED);
    when(response.getStatus()).thenReturn(401);
    when(response.readEntity(String.class)).thenReturn("{\"error\":\"invalid_client\"}");

    Clock fixedClock = Clock.fixed(baseTime, ZoneOffset.UTC);
    KeycloakTokenService service =
        new KeycloakTokenService("https://keycloak.example.com", "myrealm", "myclient", "wrongsecret", 60L, httpClient, fixedClock);

    assertThrows(IllegalStateException.class, service::getAccessToken);
  }

  @Test
  void testGetAccessToken_EmptyTokenInResponse() {
    when(response.getStatusInfo()).thenReturn(Response.Status.OK);
    when(response.readEntity(KeycloakTokenService.TokenResponse.class))
        .thenReturn(new KeycloakTokenService.TokenResponse("", 300L, "Bearer"));

    Clock fixedClock = Clock.fixed(baseTime, ZoneOffset.UTC);
    KeycloakTokenService service =
        new KeycloakTokenService("https://keycloak.example.com", "myrealm", "myclient", "mysecret", 60L, httpClient, fixedClock);

    assertThrows(IllegalStateException.class, service::getAccessToken);
  }

  private static class MutableClock extends Clock {
    private Instant instant;

    MutableClock(Instant instant) {
      this.instant = instant;
    }

    void setInstant(Instant instant) {
      this.instant = instant;
    }

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }
}
