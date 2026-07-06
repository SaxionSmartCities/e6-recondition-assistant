package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.identitystore.CredentialValidationResult;
import jakarta.security.enterprise.identitystore.IdentityStore;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;
import nl.saxion.e6.recondition.config.SecurityConfiguration;
import nl.saxion.e6.recondition.domain.RoleType;
import org.slf4j.Logger;

@RequestScoped
public class E6IdentityStore implements IdentityStore {
  @Inject private Logger logger;
  @Inject private SecurityConfiguration securityConfiguration;
  //  @Inject private UserService userService;
  //  @Inject private JsonWebToken webToken;
  //  @Inject private SecurityIdentityHolder securityIdentityHolder;
  @Inject SecurityIdentityFactory securityIdentityFactory;

  @Override
  public Set<ValidationType> validationTypes() {
    return EnumSet.of(ValidationType.PROVIDE_GROUPS);
  }

  @Override
  public Set<String> getCallerGroups(CredentialValidationResult result) {
    logger.debug("IdentityStore is called");
    var si = securityIdentityFactory.createSecurityIdentity();
    Set<String> groups = new LinkedHashSet<>(si.getRealUser().getRoles());
    if (Arrays.stream(securityConfiguration.getAdmins())
        .anyMatch(s -> s.equalsIgnoreCase(si.getRealUser().getEmail()))) {
      groups.add(RoleType.ADMINISTRATOR.name());
    } else {
      groups.add(RoleType.OPERATOR.name());
    }
    if (!groups.equals(si.getRealUser().getRoles())) {
      si.getRealUser().setRoles(groups);
      securityIdentityFactory.updateUser(si.getRealUser());
    }
    return groups;
  }

  //  private SecurityIdentity createSecurityIdentity() {
  //    AppSecurityIdentity si = new AppSecurityIdentity(webToken);
  //    var user = si.getRealUser();
  //    if (!si.isAnonymous()) {
  //      var dbUser =
  //          userService.getUserByIssuerSubject(user.getIssuer(), user.getSubject()).orElse(user);
  //      if (dbUser.isNew()) {
  //          dbUser = createUser(user);
  //      } else if (dbUser.getStatus() == UserStatusType.DISABLED) {
  //        throw new ForbiddenException("User is disabled:" + dbUser.toString());
  //      }
  //      si.setRealUser(dbUser);
  //      securityIdentityHolder.setSecurityIdentity(si);
  //    }
  //    return si;
  //  }
  //
  //  private User createUser(User u) {
  //    try {
  //      return userService.createUser(u);
  //    } catch (BadRequestException e) {
  //      throw new IllegalStateException(e);
  //    }
  //  }
  //
  //  private void updateUser(User u) {
  //    try {
  //      userService.updateUser(u);
  //    } catch (NotFoundException e) {
  //      throw new IllegalStateException(e);
  //    }
  //  }

}
