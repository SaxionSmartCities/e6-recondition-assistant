package nl.saxion.e6.recondition.security;

import nl.saxion.e6.recondition.domain.entity.User;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.security.Principal;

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

  default boolean isWorker() {
    return false;
  }


}
