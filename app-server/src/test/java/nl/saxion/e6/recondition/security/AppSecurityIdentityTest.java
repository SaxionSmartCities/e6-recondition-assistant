package nl.saxion.e6.recondition.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import nl.saxion.e6.recondition.domain.entity.User;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;

class AppSecurityIdentityTest {

  @Test
  void testConstructor_NullArgumentsThrowException() {
    JsonWebToken token = mock(JsonWebToken.class);
    User user = new User();

    assertThrows(NullPointerException.class, () -> new AppSecurityIdentity(null, user));
    assertThrows(NullPointerException.class, () -> new AppSecurityIdentity(token, null));
  }

  @Test
  void testAppSecurityIdentity_ValidState() {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getName()).thenReturn("user-123");

    User user = new User();
    user.setSubject("user-123");
    user.setEmail("user@example.com");

    AppSecurityIdentity identity = new AppSecurityIdentity(token, user);

    assertFalse(identity.isAnonymous());
    assertEquals(token, identity.getPrincipal());
    assertEquals(token, identity.getToken());
    assertEquals(user, identity.getRealUser());
    assertNotNull(identity.toString());
  }

  @Test
  void testIsAnonymous_WhenNameIsAnonymous() {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getName()).thenReturn("anonymous");

    User user = new User();
    user.setSubject("anonymous");

    AppSecurityIdentity identity = new AppSecurityIdentity(token, user);
    assertTrue(identity.isAnonymous());
  }

  @Test
  void testIsAnonymous_WhenNameIsNull() {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getName()).thenReturn(null);

    User user = new User();

    AppSecurityIdentity identity = new AppSecurityIdentity(token, user);
    assertTrue(identity.isAnonymous());
  }
}
