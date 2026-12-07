package nl.saxion.e6.recondition.security;

import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import nl.saxion.e6.recondition.exceptions.InvalidTokenClaimsException;
import nl.saxion.e6.recondition.jaxrs.ErrorResponse;
import nl.saxion.e6.recondition.utils.ExceptionUtil;

@Provider
@Priority(Priorities.AUTHENTICATION + 100) // Executes immediately after authentication
public class SecurityIdentityFilter implements ContainerRequestFilter {

    @Inject private SecurityIdentityFactory securityIdentityFactory;

    @Override
    public void filter(ContainerRequestContext requestContext) {
        // Guarantees creation of either an authenticated AppSecurityIdentity
        // or an AnonymousSecurityIdentity, setting it into SecurityIdentityHolder
        try {
            securityIdentityFactory.createSecurityIdentity(requestContext.getSecurityContext());
        } catch (InvalidTokenClaimsException e) {
            boolean missingOrganization = e instanceof MissingOrganizationException;
            String code = missingOrganization ? "MISSING_ORGANIZATION" : "INVALID_TOKEN_CLAIMS";
            String message = missingOrganization
                    ? "Your account has no organization. Please contact your administrator"
                    : "Your account information is invalid. Please contact your administrator";
            var msg = ExceptionUtil.unwindExceptionLocalized(message, e);
            requestContext.abortWith(Response.status(Response.Status.UNAUTHORIZED)
                    .header("WWW-Authenticate", "Bearer error=\"invalid_token\"")
                    .type(MediaType.APPLICATION_JSON)
                    .entity(new ErrorResponse(Response.Status.UNAUTHORIZED, code, msg))
                    .build());
        }
    }
}