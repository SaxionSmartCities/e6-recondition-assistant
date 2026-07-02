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

@RequestScoped
public class SecurityIdentityFactory {

  //  private final JsonWebToken token;
  @Inject private JsonWebToken token;
  @Inject private Logger logger;
  @Inject private UserService userService;
  @Inject private SecurityIdentityHolder securityIdentityHolder;
  private AppSecurityIdentity si;

  public SecurityIdentity createSecurityIdentity() {
    si = new AppSecurityIdentity(token);
    var user = si.getRealUser();
    if (!si.isAnonymous()) {
      var dbUser =
          userService
              .getUserByIssuerSubject(User.USER_ORGANIZATION, user.getIssuer(), user.getSubject())
              .orElse(user);
      if (dbUser.isNew()) {
        dbUser = createUser(user);
      } else if (dbUser.getStatus() == UserStatusType.DISABLED) {
        throw new ForbiddenException("User is disabled:" + dbUser.toString());
      }
      si.setRealUser(dbUser);
      securityIdentityHolder.setSecurityIdentity(si);
    }
    return si;
  }

  private User createUser(User u) {
    try {
      return userService.createUser(u);
    } catch (BadRequestException e) {
      throw new IllegalStateException(e);
    }
  }

  public void updateUser(User u) {
    if (u == null || u.isNew()) {
      throw new IllegalStateException("Cannot update new user");
    }
    logger.debug("Updating user: {} with roles {}", u, u.getRoles());
    try {
      var dbUser = userService.updateUser(u);
      si.setRealUser(dbUser);
    } catch (NotFoundException e) {
      throw new IllegalStateException(e);
    }
  }
}
