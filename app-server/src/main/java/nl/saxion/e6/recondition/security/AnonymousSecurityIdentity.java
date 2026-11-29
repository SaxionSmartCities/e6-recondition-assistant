package nl.saxion.e6.recondition.security;

import jakarta.enterprise.inject.Vetoed;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.security.Principal;
import java.util.Collections;

@Vetoed
public class AnonymousSecurityIdentity implements SecurityIdentity {

    public static final AnonymousSecurityIdentity INSTANCE = new AnonymousSecurityIdentity();
    private final User anonymousUser;

    public AnonymousSecurityIdentity() {
        this.anonymousUser = new User();
        this.anonymousUser.setSubject("anonymous");
        this.anonymousUser.setDisplayName("Anonymous");
        this.anonymousUser.setStatus(UserStatusType.ACTIVE);
        this.anonymousUser.setRoles(Collections.emptySet());
    }

    @Override
    public Principal getPrincipal() {
        return null;
    }

    @Override
    public JsonWebToken getToken() {
        return null;
    }

    @Override
    public User getRealUser() {
        return anonymousUser;
    }

    @Override
    public boolean isAnonymous() {
        return true;
    }
}