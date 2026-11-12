package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ForbiddenException;
import java.util.Objects;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.exceptions.BadRequestException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.service.UserService;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.slf4j.Logger;

@RequestScoped
public class SecurityIdentityFactory {

  @Inject private JsonWebToken token;
  @Inject private Logger logger;
  @Inject private UserService userService;
  @Inject private KeycloakJwtUserMapper userMapper;
  @Inject private SecurityIdentityHolder securityIdentityHolder;

  public void createSecurityIdentity() {
    if (token == null || token.getName() == null || "anonymous".equals(token.getName())) {
      securityIdentityHolder.setSecurityIdentity(AnonymousSecurityIdentity.INSTANCE);
      return;
    }

    User tokenUser = userMapper.mapToUser(token);
    User authenticatedUser = reconcileUser(tokenUser);

    AppSecurityIdentity identity = new AppSecurityIdentity(token, authenticatedUser);
    securityIdentityHolder.setSecurityIdentity(identity);
  }

  public User reconcileUser(User tokenUser) {
    if (tokenUser == null) {
      return null;
    }

    var dbUserOpt =
        userService.getUserByIssuerSubject(
            User.USER_ORGANIZATION, tokenUser.getIssuer(), tokenUser.getSubject());

    if (dbUserOpt.isEmpty()) {
      return createUser(tokenUser);
    }

    User dbUser = dbUserOpt.get();
    if (dbUser.getStatus() == UserStatusType.DISABLED) {
      throw new ForbiddenException("User is disabled: " + dbUser);
    }

    if (syncAttributesIfChanged(dbUser, tokenUser)) {
      dbUser = updateUser(dbUser);
    }
    return dbUser;
  }

  private boolean syncAttributesIfChanged(User dbUser, User tokenUser) {
    boolean changed = false;
    if (!Objects.equals(dbUser.getDisplayName(), tokenUser.getDisplayName())) {
      dbUser.setDisplayName(tokenUser.getDisplayName());
      changed = true;
    }
    if (!Objects.equals(dbUser.getEmail(), tokenUser.getEmail())) {
      dbUser.setEmail(tokenUser.getEmail());
      changed = true;
    }
    if (!Objects.equals(dbUser.getRoles(), tokenUser.getRoles())) {
      dbUser.setRoles(tokenUser.getRoles());
      changed = true;
    }
    if (tokenUser.getOrganization() != null
        && dbUser.getOrganization() != null
        && dbUser.getOrganization().isSame(tokenUser.getOrganization())) {
      tokenUser.getOrganization().setId(dbUser.getOrganization().getId());
      dbUser.setOrganization(tokenUser.getOrganization());
      changed = true;
    }
    return changed;
  }

  private User createUser(User u) {
    try {
      return userService.createUser(u);
    } catch (BadRequestException e) {
      throw new IllegalStateException(e);
    }
  }

  private User updateUser(User u) {
    if (u == null || u.isNew()) {
      throw new IllegalStateException("Cannot update new user");
    }
    logger.debug("Updating user: {} with roles {}", u, u.getRoles());
    try {
      return userService.updateUser(u);
    } catch (NotFoundException e) {
      throw new IllegalStateException(e);
    }
  }
}
