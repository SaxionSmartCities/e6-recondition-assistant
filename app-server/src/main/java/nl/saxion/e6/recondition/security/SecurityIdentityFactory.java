package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ForbiddenException;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.exceptions.BadRequestException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.service.UserService;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.slf4j.Logger;

import java.util.Objects;

@RequestScoped
public class SecurityIdentityFactory {

  //  private final JsonWebToken token;
  @Inject private JsonWebToken token;
  @Inject private Logger logger;
  @Inject private UserService userService;
  @Inject private SecurityIdentityHolder securityIdentityHolder;

  public void createSecurityIdentity() {
    if (token == null || token.getName() == null || "anonymous".equals(token.getName())) {
      securityIdentityHolder.setSecurityIdentity(AnonymousSecurityIdentity.INSTANCE);
    } else {
      var asi = new AppSecurityIdentity(token);
      var tokenUser = asi.getRealUser();
      if (tokenUser != null && !asi.isAnonymous()) {
        var dbUserOpt = userService.getUserByIssuerSubject(
                User.USER_ORGANIZATION, tokenUser.getIssuer(), tokenUser.getSubject());

        if (dbUserOpt.isEmpty()) {
          // Just-in-time creation for new users
          var createdUser = createUser(tokenUser);
          asi.setRealUser(createdUser);
        } else {
          var dbUser = dbUserOpt.get();
          if (dbUser.getStatus() == UserStatusType.DISABLED) {
            throw new ForbiddenException("User is disabled: " + dbUser);
          }

          // Synchronize mutable attributes only when changes occur
          if (syncAttributesIfChanged(dbUser, tokenUser)) {
            dbUser = updateUser(dbUser);
          }
          asi.setRealUser(dbUser);
        }
      }
      securityIdentityHolder.setSecurityIdentity(asi);
    }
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
    if (tokenUser.getOrganization() != null && dbUser.getOrganization().isSame(tokenUser.getOrganization())) {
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
