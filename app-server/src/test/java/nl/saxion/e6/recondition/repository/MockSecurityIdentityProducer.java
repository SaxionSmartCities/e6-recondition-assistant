package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.context.ApplicationScoped;
import java.security.Principal;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;

@ApplicationScoped
public class MockSecurityIdentityProducer {
    private static User caller;

    public static void setCaller(User user) {
        caller = user;
    }

    @Produces
    public SecurityIdentity produceSecurityIdentity() {
        return new SecurityIdentity() {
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
                return caller;
            }

            @Override
            public boolean isAnonymous() {
                return false;
            }
        };
    }
}
