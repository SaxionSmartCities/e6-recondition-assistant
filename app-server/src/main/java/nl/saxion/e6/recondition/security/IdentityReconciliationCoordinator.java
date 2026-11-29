package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.Transactional;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.service.OrganizationService;
import nl.saxion.e6.recondition.service.UserService;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.hibernate.exception.ConstraintViolationException;

import java.util.Set;

@ApplicationScoped
public class IdentityReconciliationCoordinator {
    private static final int MAX_ATTEMPTS = 3;
    private static final Set<String> USER_CONSTRAINTS =
            Set.of("unique_issuer_subject", "unique_issuer_email");
    private static final Set<String> ORGANIZATION_CONSTRAINTS =
            Set.of("unique_organization_managed_id", "organization_code_key", "organization_email_domain_key");

    @Inject
    private UserService userService;
    @Inject
    private OrganizationService organizationService;
    @Inject
    private KeycloakJwtUserMapper userMapper;
    public final static String POSTGRES_UNIQUE_CONSTRAINT_VIOLATION = "23505";

    @Transactional(Transactional.TxType.NOT_SUPPORTED)
    public User reconcile(JsonWebToken token) {
        for (int attempt = 1; ; attempt++) {
            User tokenUser = userMapper.mapToUser(token);
            String issuer = tokenUser.getIssuer();
            String subject = tokenUser.getSubject();
            String managedId = tokenUser.getOrganization().getManagedId();
            boolean userExisted = userService.getUserByIssuerSubject(User.USER_ORGANIZATION, issuer, subject).isPresent();
            boolean organizationExisted = organizationService.getOrganizationByManagedId(managedId).isPresent();
            try {
                return userService.reconcileTokenUser(tokenUser);
            } catch (RuntimeException failure) {
                if (attempt >= MAX_ATTEMPTS
                        || !isRetryable(failure, issuer, subject, managedId, userExisted, organizationExisted)) {
                    throw failure;
                }
            }
        }
    }

    private boolean isRetryable(RuntimeException failure, String issuer, String subject,
                                String managedId, boolean userExisted, boolean organizationExisted) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof OptimisticLockException
                    || cause instanceof org.hibernate.StaleStateException) {
                return true;
            }
            if (cause instanceof ConstraintViolationException violation
                    && POSTGRES_UNIQUE_CONSTRAINT_VIOLATION.equals(violation.getSQLState())) {
                String constraint = violation.getConstraintName();
                if (constraint != null && USER_CONSTRAINTS.contains(constraint)) {
                    return !userExisted && userService
                            .getUserByIssuerSubject(User.USER_ORGANIZATION, issuer, subject)
                            .isPresent();
                }
                if (constraint != null && ORGANIZATION_CONSTRAINTS.contains(constraint)) {
                    return !organizationExisted && organizationService
                            .getOrganizationByManagedId(managedId)
                            .isPresent();
                }
                return false;
            }
        }
        return false;
    }
}