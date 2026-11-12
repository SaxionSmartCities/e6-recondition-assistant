package nl.saxion.e6.recondition.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.ForbiddenException;
import java.lang.reflect.Field;
import java.util.Optional;
import java.util.Set;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.service.UserService;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

class SecurityIdentityFactoryTest {

  private SecurityIdentityFactory factory;
  private JsonWebToken token;
  private Logger logger;
  private UserService userService;
  private KeycloakJwtUserMapper userMapper;
  private SecurityIdentityHolder securityIdentityHolder;

  @BeforeEach
  void setUp() throws Exception {
    factory = new SecurityIdentityFactory();
    token = mock(JsonWebToken.class);
    logger = mock(Logger.class);
    userService = mock(UserService.class);
    userMapper = mock(KeycloakJwtUserMapper.class);
    securityIdentityHolder = new SecurityIdentityHolder();

    setField(factory, "token", token);
    setField(factory, "logger", logger);
    setField(factory, "userService", userService);
    setField(factory, "userMapper", userMapper);
    setField(factory, "securityIdentityHolder", securityIdentityHolder);
  }

  private void setField(Object target, String fieldName, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(fieldName);
    field.setAccessible(true);
    field.set(target, value);
  }

  @Test
  void testCreateSecurityIdentity_AnonymousWhenTokenIsNull() throws Exception {
    setField(factory, "token", null);
    factory.createSecurityIdentity();

    SecurityIdentity identity = securityIdentityHolder.getSecurityIdentity();
    assertTrue(identity.isAnonymous());
    assertEquals(AnonymousSecurityIdentity.INSTANCE, identity);
  }

  @Test
  void testCreateSecurityIdentity_AnonymousWhenTokenNameIsAnonymous() {
    when(token.getName()).thenReturn("anonymous");
    factory.createSecurityIdentity();

    SecurityIdentity identity = securityIdentityHolder.getSecurityIdentity();
    assertTrue(identity.isAnonymous());
    assertEquals(AnonymousSecurityIdentity.INSTANCE, identity);
  }

  @Test
  void testCreateSecurityIdentity_AuthenticatedUser_CreatesJITUser() throws Exception {
    when(token.getName()).thenReturn("user-123");

    User tokenUser = new User();
    tokenUser.setIssuer("https://auth.example.com");
    tokenUser.setSubject("user-123");
    tokenUser.setEmail("user@example.com");
    tokenUser.setRoles(Set.of("operator"));

    User createdDbUser = new User();
    createdDbUser.setId(10L);
    createdDbUser.setIssuer("https://auth.example.com");
    createdDbUser.setSubject("user-123");
    createdDbUser.setEmail("user@example.com");
    createdDbUser.setRoles(Set.of("operator"));

    when(userMapper.mapToUser(token)).thenReturn(tokenUser);
    when(userService.getUserByIssuerSubject(User.USER_ORGANIZATION, "https://auth.example.com", "user-123"))
        .thenReturn(Optional.empty());
    when(userService.createUser(tokenUser)).thenReturn(createdDbUser);

    factory.createSecurityIdentity();

    SecurityIdentity identity = securityIdentityHolder.getSecurityIdentity();
    assertFalse(identity.isAnonymous());
    assertEquals(createdDbUser, identity.getRealUser());
    assertEquals(token, identity.getToken());
    verify(userService).createUser(tokenUser);
  }

  @Test
  void testReconcileUser_ExistingDisabledUser_ThrowsForbiddenException() {
    User tokenUser = new User();
    tokenUser.setIssuer("https://auth.example.com");
    tokenUser.setSubject("user-disabled");

    User disabledDbUser = new User();
    disabledDbUser.setId(20L);
    disabledDbUser.setStatus(UserStatusType.DISABLED);
    disabledDbUser.setIssuer("https://auth.example.com");
    disabledDbUser.setSubject("user-disabled");

    when(userService.getUserByIssuerSubject(User.USER_ORGANIZATION, "https://auth.example.com", "user-disabled"))
        .thenReturn(Optional.of(disabledDbUser));

    assertThrows(ForbiddenException.class, () -> factory.reconcileUser(tokenUser));
  }

  @Test
  void testReconcileUser_ExistingActiveUserWithChangedRoles_UpdatesUser() throws Exception {
    User tokenUser = new User();
    tokenUser.setIssuer("https://auth.example.com");
    tokenUser.setSubject("user-123");
    tokenUser.setEmail("user@example.com");
    tokenUser.setRoles(Set.of("technician", "supervisor"));

    User existingDbUser = new User();
    existingDbUser.setId(30L);
    existingDbUser.setStatus(UserStatusType.ACTIVE);
    existingDbUser.setIssuer("https://auth.example.com");
    existingDbUser.setSubject("user-123");
    existingDbUser.setEmail("user@example.com");
    existingDbUser.setRoles(Set.of("operator"));

    User updatedDbUser = new User();
    updatedDbUser.setId(30L);
    updatedDbUser.setStatus(UserStatusType.ACTIVE);
    updatedDbUser.setIssuer("https://auth.example.com");
    updatedDbUser.setSubject("user-123");
    updatedDbUser.setEmail("user@example.com");
    updatedDbUser.setRoles(Set.of("technician", "supervisor"));

    when(userService.getUserByIssuerSubject(User.USER_ORGANIZATION, "https://auth.example.com", "user-123"))
        .thenReturn(Optional.of(existingDbUser));
    when(userService.updateUser(existingDbUser)).thenReturn(updatedDbUser);

    User result = factory.reconcileUser(tokenUser);
    assertEquals(updatedDbUser, result);
    verify(userService).updateUser(existingDbUser);
  }

  @Test
  void testReconcileUser_NullTokenUser_ReturnsNull() {
    assertNull(factory.reconcileUser(null));
  }
}
