package nl.saxion.e6.recondition.security;

import jakarta.security.enterprise.identitystore.openid.AccessToken;
import java.security.Principal;
import nl.saxion.e6.recondition.domain.User;

public interface SecurityIdentity {

  /**
   * Fetches the user performing the call.
   *
   * @return the calling principal.
   */
  Principal getPrincipal();

  /**
   * Returns the access token of the principal.
   *
   * @return A Keycloak access token.
   */
  AccessToken getToken();

  /**
   * Fetches the User record associated with calling (i.e., real) principal (and token). If the
   * object does not exist yet it is created from the token and cached. The object is not yet
   * related to the database user object. The issuer and subject are the (compsite) key between this
   * identity and the identity in the database.
   *
   * @return A user object or null if the token is not available, e.g., with an anonymous call.
   */
  User getRealUser();

  /**
   * Return whether the calling user is anonymous.
   *
   * @return true if anonymous.
   */
  boolean isAnonymous();

  /**
   * Creates a Netmobiel User object from a Keycloak Access Token.
   *
   * @param token the token
   * @return The user object or null if no token is available.
   */
  default User createUserFromToken(AccessToken token) {
    User user = null;
    if (token != null) {
      user = new User();
      var claims = token.getJwtClaims();
      user.setIssuer(
          claims.getIssuer().orElseThrow(() -> new IllegalArgumentException("No issuer in token")));
      user.setSubject(
          claims
              .getSubject()
              .orElseThrow(() -> new IllegalArgumentException("No subject in token")));
      user.setEmail(
          claims
              .getStringClaim("email")
              .orElseThrow(() -> new IllegalArgumentException("No email in token")));
      user.setDisplayName(
          claims
              .getStringClaim("name")
              .orElseThrow(() -> new IllegalArgumentException("No name in token")));
    }
    return user;
  }

  //	default User equalizeUser(User u) {
  //		if (!Objects.equals(u.getEmail(), getToken().getEmail())) {
  //			u.setEmail(getToken().getEmail());
  //		}
  //		return u;
  //	}

}
