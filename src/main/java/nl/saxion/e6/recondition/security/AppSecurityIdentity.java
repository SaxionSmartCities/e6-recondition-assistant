package nl.saxion.e6.recondition.security;

import java.security.Principal;
import nl.saxion.e6.recondition.domain.User;
import org.eclipse.microprofile.jwt.JsonWebToken;

public class AppSecurityIdentity implements SecurityIdentity {

  private final JsonWebToken token;
  private User realUser;

  public AppSecurityIdentity(JsonWebToken token) {
    this.token = token;
  }

  @Override
  public Principal getPrincipal() {
    return token;
  }

  @Override
  public JsonWebToken getToken() {
    return token;
  }

  @Override
  public User getRealUser() {
    if (realUser == null) {
      realUser = createUserFromToken(getToken());
    }
    return realUser;
  }

  public void setRealUser(User realUser) {
    this.realUser = realUser;
  }

  @Override
  public boolean isAnonymous() {
    return token == null || token.getName() == null || "anonymous".equals(token.getName());
  }

  @Override
  public String toString() {
    return getRealUser().toString();
  }
}
