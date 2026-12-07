package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.SecurityContext;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import nl.saxion.e6.recondition.api.v1.UsersApi;
import nl.saxion.e6.recondition.api.v1.model.User;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.filter.UserFilter;
import nl.saxion.e6.recondition.mapping.PageMapper;
import nl.saxion.e6.recondition.mapping.UserMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.UserService;
import nl.saxion.e6.recondition.utils.Cursor;
import org.slf4j.Logger;

@RequestScoped
public class UsersResource implements UsersApi {
  @Inject private UserMapper userMapper;
  @Inject private PageMapper pageMapper;
  @Inject private UserService userService;
  @Inject private SecurityIdentity securityIdentity;
  @Inject private SecurityContext securityContext;

  @Inject private Logger logger;

  @Override
  public Response getUser(String userId) {
    Response rsp;
    //    logger.debug("Getting user with id {}", userId);
    //    logger.debug("Token sub is: {}, email is {}", jwt.getSubject(), jwt.getClaim("email"));
//    logger.debug(
//        "Principal is {}, roles are {}",
//        securityContext.getCallerPrincipal().getName(),
//        securityContext.getAllDeclaredCallerRoles());
    try {
      var domUser =
          "me".equals(userId)
              ? securityIdentity.getRealUser()
              : userService.getUser(
                  Long.valueOf(userId), nl.saxion.e6.recondition.domain.entity.User.USER_ORGANIZATION);
      if (domUser != null) {
        rsp = Response.ok(userMapper.map(domUser)).build();
      } else {
        rsp = Response.status(Status.NOT_FOUND).build();
      }
    } catch (BusinessException ex) {
      throw new WebApplicationException(ex);
    }
    return rsp;
  }

  @Override
  @RolesAllowed("administrator")
  public Response listUsers() {
    Response rsp;
    var users = userService.listUsers(nl.saxion.e6.recondition.domain.entity.User.USER_ORGANIZATION, new UserFilter(), new Cursor());
    rsp = Response.ok(pageMapper.mapUserPage(users)).build();
    return rsp;
  }

  public Response updateUser(String userId, User user) {
    throw new UnsupportedOperationException("updateUser() is not implemented");
  }
}
