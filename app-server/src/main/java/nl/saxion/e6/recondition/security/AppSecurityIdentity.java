package nl.saxion.e6.recondition.security;

import java.security.Principal;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.entity.User;
import org.eclipse.microprofile.jwt.JsonWebToken;

public class AppSecurityIdentity implements SecurityIdentity {

  private final JsonWebToken token;
  private final User realUser;

  public AppSecurityIdentity(JsonWebToken token, User realUser) {
    this.token = Objects.requireNonNull(token, "token must not be null");
    this.realUser = Objects.requireNonNull(realUser, "realUser must not be null");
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
    return realUser;
  }

  @Override
  public boolean isAnonymous() {
    return token.getName() == null || "anonymous".equals(token.getName());
  }

  @Override
  public String toString() {
    return realUser.toString();
  }
}
