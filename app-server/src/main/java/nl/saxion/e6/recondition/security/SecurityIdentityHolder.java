package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.RequestScoped;
import jakarta.enterprise.inject.Produces;

import java.util.Objects;

@RequestScoped
public class SecurityIdentityHolder {
    private SecurityIdentity securityIdentity;

    @Produces
    @RequestScoped
    public SecurityIdentity getSecurityIdentity() {
        return Objects.requireNonNullElse(securityIdentity, AnonymousSecurityIdentity.INSTANCE);
    }

    public void setSecurityIdentity(SecurityIdentity securityIdentity) {
        this.securityIdentity = securityIdentity;
    }
}
