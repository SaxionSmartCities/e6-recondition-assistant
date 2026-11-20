package nl.saxion.e6.reconditioner.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class BearerAuthFilterTest {

  @Test
  void testFilter_InjectsBearerToken() throws IOException {
    KeycloakTokenService tokenService = mock(KeycloakTokenService.class);
    when(tokenService.getAccessToken()).thenReturn("my-secret-token");

    ClientRequestContext requestContext = mock(ClientRequestContext.class);
    MultivaluedMap<String, Object> headers = new MultivaluedHashMap<>();
    when(requestContext.getHeaders()).thenReturn(headers);

    BearerAuthFilter filter = new BearerAuthFilter(tokenService);
    filter.filter(requestContext);

    assertEquals("Bearer my-secret-token", headers.getFirst(HttpHeaders.AUTHORIZATION));
    verify(tokenService).getAccessToken();
  }

  @Test
  void testFilter_BlankToken_DoesNotInjectHeader() throws IOException {
    KeycloakTokenService tokenService = mock(KeycloakTokenService.class);
    when(tokenService.getAccessToken()).thenReturn("   ");

    ClientRequestContext requestContext = mock(ClientRequestContext.class);
    MultivaluedMap<String, Object> headers = new MultivaluedHashMap<>();
    when(requestContext.getHeaders()).thenReturn(headers);

    BearerAuthFilter filter = new BearerAuthFilter(tokenService);
    filter.filter(requestContext);

    assertEquals(0, headers.size());
  }
}
