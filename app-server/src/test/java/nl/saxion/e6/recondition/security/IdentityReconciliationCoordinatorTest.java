package nl.saxion.e6.recondition.security;

import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.Transactional;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.service.OrganizationService;
import nl.saxion.e6.recondition.service.UserService;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Optional;

import static nl.saxion.e6.recondition.security.IdentityReconciliationCoordinator.POSTGRES_UNIQUE_CONSTRAINT_VIOLATION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IdentityReconciliationCoordinatorTest {
    private IdentityReconciliationCoordinator coordinator;
    private UserService users;
    private OrganizationService organizations;
    private KeycloakJwtUserMapper mapper;
    private JsonWebToken token;

    @BeforeEach
    void setUp() throws Exception {
        coordinator = new IdentityReconciliationCoordinator();
        users = mock(UserService.class);
        organizations = mock(OrganizationService.class);
        mapper = mock(KeycloakJwtUserMapper.class);
        token = mock(JsonWebToken.class);
        inject("userService", users);
        inject("organizationService", organizations);
        inject("userMapper", mapper);
        when(mapper.mapToUser(token)).thenAnswer(invocation -> tokenUser());
        when(users.getUserByIssuerSubject(anyString(), anyString(), anyString())).thenReturn(Optional.empty());
        when(organizations.getOrganizationByManagedId("org")).thenReturn(Optional.empty());
    }

    @Test
    void retriesUserCreationRaceWithFreshMappedEntity() {
        User result = tokenUser();
        when(users.getUserByIssuerSubject(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty(), Optional.of(result), Optional.of(result));
        when(users.reconcileTokenUser(any())).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(42L);
            throw new RuntimeException(violation("unique_issuer_email", POSTGRES_UNIQUE_CONSTRAINT_VIOLATION));
        }).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            assertNull(user.getId());
            return result;
        });
        assertSame(result, coordinator.reconcile(token));
        verify(mapper, times(2)).mapToUser(token);
    }

    @Test
    void retriesOrganizationCreationRace() {
        Organization existing = new Organization();
        when(organizations.getOrganizationByManagedId("org"))
                .thenReturn(Optional.empty(), Optional.of(existing), Optional.of(existing));
        User result = tokenUser();
        RuntimeException failure = new RuntimeException(violation("organization_code_key", POSTGRES_UNIQUE_CONSTRAINT_VIOLATION));
        when(users.reconcileTokenUser(any()))
                .thenThrow(failure)
                .thenReturn(result);
        assertSame(result, coordinator.reconcile(token));
    }

    @Test
    void doesNotRetryUnrelatedConflictOrPreexistingIdentity() {
        User existing = tokenUser();
        when(users.getUserByIssuerSubject(anyString(), anyString(), anyString())).thenReturn(Optional.of(existing));
        RuntimeException failure = new RuntimeException(violation("unique_issuer_email", POSTGRES_UNIQUE_CONSTRAINT_VIOLATION));
        when(users.reconcileTokenUser(any())).thenThrow(failure);
        assertSame(failure, assertThrows(RuntimeException.class, () -> coordinator.reconcile(token)));
        verify(users, times(1)).reconcileTokenUser(any());
    }

    @Test
    void doesNotRetryMissingKeyUnknownConstraintOrNonUniqueFailure() {
        for (ConstraintViolationException violation : new ConstraintViolationException[]{
                violation("unique_issuer_subject", POSTGRES_UNIQUE_CONSTRAINT_VIOLATION),
                violation("other_key", POSTGRES_UNIQUE_CONSTRAINT_VIOLATION), violation(null, POSTGRES_UNIQUE_CONSTRAINT_VIOLATION),
                violation("unique_issuer_email", "23502")}) {
            RuntimeException failure = new RuntimeException(violation);
            doThrow(failure).when(users).reconcileTokenUser(any());
            assertSame(failure, assertThrows(RuntimeException.class, () -> coordinator.reconcile(token)));
        }
        verify(users, times(4)).reconcileTokenUser(any());
    }

    @Test
    void optimisticLockRetriesAreBounded() throws Exception {
        OptimisticLockException failure = new OptimisticLockException();
        when(users.reconcileTokenUser(any())).thenThrow(failure);
        assertSame(failure, assertThrows(OptimisticLockException.class, () -> coordinator.reconcile(token)));
        verify(users, times(3)).reconcileTokenUser(any());
        assertEquals(Transactional.TxType.NOT_SUPPORTED,
                IdentityReconciliationCoordinator.class.getMethod("reconcile", JsonWebToken.class)
                        .getAnnotation(Transactional.class).value());
    }

    private ConstraintViolationException violation(String name, String state) {
        ConstraintViolationException exception = mock(ConstraintViolationException.class);
        when(exception.getConstraintName()).thenAnswer(invocation -> name);
        when(exception.getSQLState()).thenReturn(state);
        return exception;
    }

    private User tokenUser() {
        Organization organization = new Organization();
        organization.setManagedId("org");
        User user = new User();
        user.setIssuer("issuer");
        user.setSubject("subject");
        user.setOrganization(organization);
        return user;
    }

    private void inject(String name, Object value) throws Exception {
        Field field = IdentityReconciliationCoordinator.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(coordinator, value);
    }
}