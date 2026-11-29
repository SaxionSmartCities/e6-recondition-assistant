package nl.saxion.e6.recondition.security;

import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.ext.Provider;

@Provider
@Priority(Priorities.AUTHENTICATION + 100) // Executes immediately after authentication
public class SecurityIdentityFilter implements ContainerRequestFilter {

    @Inject private SecurityIdentityFactory securityIdentityFactory;

    @Override
    public void filter(ContainerRequestContext requestContext) {
        // Guarantees creation of either an authenticated AppSecurityIdentity
        // or an AnonymousSecurityIdentity, setting it into SecurityIdentityHolder
        securityIdentityFactory.createSecurityIdentity();
    }
}