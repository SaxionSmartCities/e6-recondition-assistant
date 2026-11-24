package nl.saxion.e6.reconditioner.auth;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OAuthTokenServiceTest {
  private final Instant baseTime = Instant.parse("2026-01-01T12:00:00Z");
  private final MutableClock clock = new MutableClock(baseTime);
  private final AtomicInteger calls = new AtomicInteger();
  private final AtomicReference<String> requestBody = new AtomicReference<>();
  private final AtomicReference<String> responseBody = new AtomicReference<>();
  private int status = 200;
  private HttpServer server;

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/realms/myrealm/protocol/openid-connect/token", exchange -> {
      calls.incrementAndGet();
      requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      byte[] body = responseBody.get().getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "application/json");
      exchange.sendResponseHeaders(status, body.length);
      try (var output = exchange.getResponseBody()) {
        output.write(body);
      }
    });
    server.start();
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
  }

  private OAuthTokenService service(String secret, long margin) {
    return new OAuthTokenService("http://127.0.0.1:" + server.getAddress().getPort() + "/",
        "myrealm", "myclient", secret, margin, clock);
  }

  @Test
  void requestsAndCachesClientCredentialsToken() {
    responseBody.set("{\"access_token\":\"token-123\",\"token_type\":\"Bearer\",\"expires_in\":100}");
    OAuthTokenService service = service("mysecret", 30);
    assertEquals("token-123", service.getAccessToken());
    assertEquals("token-123", service.getAccessToken());
    assertEquals(1, calls.get());
    assertTrue(requestBody.get().contains("grant_type=client_credentials"));
    assertTrue(requestBody.get().contains("client_id=myclient"));
    assertTrue(requestBody.get().contains("client_secret=mysecret"));
    clock.instant = baseTime.plusSeconds(70);
    service.getAccessToken();
    assertEquals(2, calls.get());
  }

  @Test
  void rejectsBlankSecretWithoutSendingRequest() {
    assertThrows(IllegalStateException.class, () -> service("", 30).getAccessToken());
    assertEquals(0, calls.get());
  }

  @Test
  void rejectsOAuthErrorsAndMalformedResponses() {
    status = 401;
    responseBody.set("{\"error\":\"invalid_client\"}");
    OAuthTokenService service = service("bad", 30);
    assertThrows(IllegalStateException.class, service::getAccessToken);
    status = 200;
    responseBody.set("{\"access_token\":\"\",\"token_type\":\"Bearer\"}");
    assertThrows(IllegalStateException.class, service::getAccessToken);
  }

  @Test
  void doesNotCacheShortLivedTokenBeyondItsExpiry() {
    responseBody.set("{\"access_token\":\"token\",\"token_type\":\"Bearer\",\"expires_in\":2}");
    OAuthTokenService service = service("secret", 60);
    service.getAccessToken();
    clock.instant = baseTime.plusSeconds(2);
    service.getAccessToken();
    assertEquals(2, calls.get());
  }

  private static class MutableClock extends Clock {
    private Instant instant;
    MutableClock(Instant instant) { this.instant = instant; }
    @Override public ZoneId getZone() { return ZoneOffset.UTC; }
    @Override public Clock withZone(ZoneId zone) { return this; }
    @Override public Instant instant() { return instant; }
  }
}
