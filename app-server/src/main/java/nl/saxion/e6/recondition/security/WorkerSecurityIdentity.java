package nl.saxion.e6.recondition.security;

import jakarta.enterprise.inject.Vetoed;

import java.security.Principal;
import java.util.Objects;

import jakarta.inject.Inject;
import nl.saxion.e6.recondition.domain.entity.User;
import org.eclipse.microprofile.jwt.JsonWebToken;

@Vetoed
public class WorkerSecurityIdentity implements SecurityIdentity {
  private final JsonWebToken token;

  @Inject
  public WorkerSecurityIdentity( JsonWebToken token) {
    this.token = Objects.requireNonNull(token);
  }

  @Override public Principal getPrincipal() { return token; }
  @Override public JsonWebToken getToken() { return token; }
  @Override public User getRealUser() { return null; }
  @Override public boolean isAnonymous() { return false; }
  @Override public boolean isWorker() { return true; }
}