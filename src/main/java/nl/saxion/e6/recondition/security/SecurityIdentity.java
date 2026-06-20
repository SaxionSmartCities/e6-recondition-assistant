package nl.saxion.e6.recondition.security;

import java.security.Principal;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import org.eclipse.microprofile.jwt.JsonWebToken;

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
  JsonWebToken getToken();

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
  default User createUserFromToken(JsonWebToken token) {
    User user = null;
    if (token != null) {
      user = new User();
      user.setStatus(UserStatusType.ACTIVE);
      user.setIssuer(token.getIssuer());
      user.setSubject(token.getSubject());
      user.setEmail(token.getClaim("email"));
      if (user.getSubject() == null) {
        user.setSubject("anonymous");
      }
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
