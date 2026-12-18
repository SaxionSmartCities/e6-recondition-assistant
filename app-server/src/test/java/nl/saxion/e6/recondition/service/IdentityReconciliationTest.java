package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.enterprise.event.Event;
import jakarta.transaction.Transactional;

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.Set;

import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.event.UserFirstLoginEvent;
import nl.saxion.e6.recondition.exceptions.InvalidTokenClaimsException;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import nl.saxion.e6.recondition.repository.UserDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class IdentityReconciliationTest {
    private UserService userService;
    private OrganizationService organizationService;
    private UserDao userDao;
    private OrganizationDao organizationDao;
    private OrganizationService organizationDependency;
    private Event<UserFirstLoginEvent> userFirstLoginEvent;

    @BeforeEach
    void setUp() throws Exception {
        userService = new UserService();
        organizationService = new OrganizationService();
        userDao = mock(UserDao.class);
        organizationDao = mock(OrganizationDao.class);
        organizationDependency = mock(OrganizationService.class);
        userFirstLoginEvent = mock(Event.class);
        inject(userService, "userDao", userDao);
        inject(userService, "organizationService", organizationDependency);
        inject(userService, "userFirstLoginEvent", userFirstLoginEvent);
        inject(organizationService, "organizationDao", organizationDao);
    }

    @Test
    void existingDisabledUserIsSynchronizedAndMovesToTokenOrganization() throws Exception {
        Organization oldOrganization = organization("old", "Old", "old", "old.example");
        Organization tokenOrganization = organization("new", "New", "new", "new.example");
        Organization managedOrganization = organization("new", "New", "new", "new.example");
        managedOrganization.setId(2L);
        User existing = user(oldOrganization);
        existing.setId(1L);
        existing.setStatus(UserStatusType.DISABLED);
        existing.setEmail("old@example.org");
        existing.setDisplayName("Old name");
        existing.setRoles(Set.of("old-role"));
        User token = user(tokenOrganization);
        token.setStatus(UserStatusType.ACTIVE);
        when(userDao.findByIssuerSubjectForUpdate(eq("issuer"), eq("subject")))
                .thenReturn(Optional.of(existing));
        when(organizationDependency.reconcileTokenOrganization(tokenOrganization))
                .thenReturn(managedOrganization);

        User result = userService.reconcileTokenUser(token);

        assertSame(existing, result);
        assertEquals(1L, result.getId());
        assertEquals(UserStatusType.DISABLED, result.getStatus());
        assertEquals(token.getEmail(), result.getEmail());
        assertEquals(token.getDisplayName(), result.getDisplayName());
        assertEquals(token.getRoles(), result.getRoles());
        assertSame(managedOrganization, result.getOrganization());
        assertEquals(Long.valueOf(100L), result.getLatestAcceptedIat());
        verify(userDao, never()).save(any());
        verify(userDao).flush();
        verify(userFirstLoginEvent, never()).fire(any());
    }

    @Test
    void newUserDefaultsToActiveAndUsesReconciledOrganization() throws Exception {
        Organization tokenOrganization = organization("new", "New", "new", "new.example");
        Organization managedOrganization = organization("new", "New", "new", "new.example");
        User token = user(tokenOrganization);
        when(userDao.findByIssuerSubjectForUpdate(eq("issuer"), eq("subject")))
                .thenReturn(Optional.empty());
        when(organizationDependency.reconcileTokenOrganization(tokenOrganization))
                .thenReturn(managedOrganization);
        when(organizationDependency.getOrganizationByManagedId("new"))
                .thenReturn(Optional.of(managedOrganization));
        when(userDao.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User result = userService.reconcileTokenUser(token);

        assertEquals(UserStatusType.ACTIVE, result.getStatus());
        assertSame(managedOrganization, result.getOrganization());
        assertEquals(token.getEmail(), result.getEmail());
        assertEquals(token.getRoles(), result.getRoles());
        assertEquals(Long.valueOf(100L), result.getLatestAcceptedIat());
        verify(userDao).save(result);
        verify(userDao).flush();
        verify(userFirstLoginEvent).fire(any(UserFirstLoginEvent.class));
    }

    @Test
    void staleTokenDoesNotChangeUserOrReconcileOrganization() {
        Organization original = organization("old", "Old", "old", "old.example");
        User existing = user(original);
        existing.setLatestAcceptedIat(101L);
        existing.setEmail("old@example.org");
        User token = user(organization("new", "New", "new", "new.example"));
        when(userDao.findByIssuerSubjectForUpdate("issuer", "subject"))
                .thenReturn(Optional.of(existing));

        assertThrows(InvalidTokenClaimsException.class, () -> userService.reconcileTokenUser(token));
        assertEquals("old@example.org", existing.getEmail());
        assertEquals(Long.valueOf(101L), existing.getLatestAcceptedIat());
        assertSame(original, existing.getOrganization());
        verify(organizationDependency, never()).reconcileTokenOrganization(any());
        verify(userDao, never()).flush();
    }

    @Test
    void equalAndNewerTokensAreAccepted() {
        Organization org = organization("id", "Name", "code", "example.org");
        User existing = user(org);
        existing.setLatestAcceptedIat(100L);
        User token = user(org);
        when(userDao.findByIssuerSubjectForUpdate("issuer", "subject"))
                .thenReturn(Optional.of(existing));
        when(organizationDependency.reconcileTokenOrganization(org)).thenReturn(org);

        assertSame(existing, userService.reconcileTokenUser(token));
        assertEquals(Long.valueOf(100L), existing.getLatestAcceptedIat());
        token.setLatestAcceptedIat(101L);
        assertSame(existing, userService.reconcileTokenUser(token));
        assertEquals(Long.valueOf(101L), existing.getLatestAcceptedIat());
    }

    @Test
    void missingTimestampIsRejectedBeforeLookup() {
        User token = user(organization("id", "Name", "code", "example.org"));
        token.setLatestAcceptedIat(null);
        assertThrows(InvalidTokenClaimsException.class, () -> userService.reconcileTokenUser(token));
        verify(userDao, never()).findByIssuerSubjectForUpdate(any(), any());
        verify(organizationDependency, never()).reconcileTokenOrganization(any());
    }

    @Test
    void existingInactiveOrganizationIsSynchronizedWithoutReactivation() throws Exception {
        Organization existing = organization("id", "Old", "old", "old.example");
        existing.setId(3L);
        existing.setStatus(OrgStatusType.INACTIVE);
        Organization token = organization("id", "New name", "new-code", "new.example");
        token.setStatus(OrgStatusType.ACTIVE);
        when(organizationDao.findByManagedId("id")).thenReturn(Optional.of(existing));
        when(organizationDao.find(3L)).thenReturn(Optional.of(existing));
        when(organizationDao.merge(existing)).thenReturn(existing);

        Organization result = organizationService.reconcileTokenOrganization(token);

        assertSame(existing, result);
        assertEquals(3L, result.getId());
        assertEquals(OrgStatusType.INACTIVE, result.getStatus());
        assertEquals("New name", result.getDisplayName());
        assertEquals("new-code", result.getCode());
        assertEquals("new.example", result.getEmailDomain());
        verify(organizationDao, never()).save(any());
    }

    @Test
    void newOrganizationDefaultsToActive() throws Exception {
        Organization token = organization("id", "Name", "code", "example.org");
        when(organizationDao.findByManagedId("id")).thenReturn(Optional.empty());
        when(organizationDao.save(any(Organization.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Organization result = organizationService.reconcileTokenOrganization(token);

        assertEquals(OrgStatusType.ACTIVE, result.getStatus());
        assertEquals("id", result.getManagedId());
        assertEquals("Name", result.getDisplayName());
        assertEquals("code", result.getCode());
        assertEquals("example.org", result.getEmailDomain());
        verify(organizationDao).save(result);
    }

    @Test
    void organizationFailurePropagatesWithoutSavingUser() throws Exception {
        Organization tokenOrganization = organization("id", "Name", "code", "example.org");
        User token = user(tokenOrganization);
        RuntimeException failure = new IllegalStateException("database unavailable");
        when(organizationDependency.reconcileTokenOrganization(tokenOrganization)).thenThrow(failure);

        assertSame(failure, assertThrows(RuntimeException.class, () -> userService.reconcileTokenUser(token)));
        verify(userDao, never()).save(any());
    }

    @Test
    void failedOrganizationUpdateSignalsRollbackWithRuntimeException() {
        Organization existing = organization("id", "Old", "code", "example.org");
        existing.setId(3L);
        Organization token = organization("id", "New", "code", "example.org");
        when(organizationDao.findByManagedId("id")).thenReturn(Optional.of(existing));
        when(organizationDao.find(3L)).thenReturn(Optional.empty());

        IllegalStateException failure =
                assertThrows(
                        IllegalStateException.class,
                        () -> organizationService.reconcileTokenOrganization(token));

        assertEquals("Cannot synchronize token organization", failure.getMessage());
        verify(organizationDao, never()).merge(any());
    }

    @Test
    void reconciliationTransactionBoundariesAreDeclared() throws Exception {
        Transactional userTransaction =
                UserService.class.getMethod("reconcileTokenUser", User.class).getAnnotation(Transactional.class);
        Transactional organizationTransaction =
                OrganizationService.class
                        .getMethod("reconcileTokenOrganization", Organization.class)
                        .getAnnotation(Transactional.class);
        if (organizationTransaction == null) {
            organizationTransaction = OrganizationService.class.getAnnotation(Transactional.class);
        }
        assertEquals(Transactional.TxType.REQUIRES_NEW, userTransaction.value());
        assertEquals(Transactional.TxType.REQUIRED, organizationTransaction.value());
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static User user(Organization organization) {
        User user = new User();
        user.setIssuer("issuer");
        user.setSubject("subject");
        user.setEmail("new@example.org");
        user.setDisplayName("New name");
        user.setRoles(Set.of("operator"));
        user.setLatestAcceptedIat(100L);
        user.setOrganization(organization);
        return user;
    }

    private static Organization organization(String id, String name, String code, String domain) {
        Organization organization = new Organization();
        organization.setManagedId(id);
        organization.setDisplayName(name);
        organization.setCode(code);
        organization.setEmailDomain(domain);
        return organization;
    }
}
