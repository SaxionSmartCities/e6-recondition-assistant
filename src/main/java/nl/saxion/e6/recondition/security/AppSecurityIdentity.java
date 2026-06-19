package nl.saxion.e6.recondition.security;

import jakarta.security.enterprise.identitystore.openid.AccessToken;
import java.security.Principal;
import nl.saxion.e6.recondition.domain.User;

public class AppSecurityIdentity implements SecurityIdentity {

  private final Principal principal;
  private final AccessToken token;
  private User realUser;

  public AppSecurityIdentity(Principal principal, AccessToken token) {
    this.principal = principal;
    this.token = token;
  }

  @Override
  public Principal getPrincipal() {
    return principal;
  }

  @Override
  public AccessToken getToken() {
    return token;
  }

  @Override
  public User getRealUser() {
    if (realUser == null) {
      realUser = createUserFromToken(getToken());
    }
    return realUser;
  }

  @Override
  public boolean isAnonymous() {
    return principal == null || "anonymous".equals(principal.getName());
  }

  @Override
  public String toString() {
    return getRealUser().toString();
  }
}
