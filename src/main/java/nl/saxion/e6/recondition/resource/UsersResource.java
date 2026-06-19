package nl.saxion.e6.recondition.resource;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.core.UriInfo;
import nl.saxion.e6.recondition.api.v1.UsersApi;
import nl.saxion.e6.recondition.api.v1.model.User;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.filter.UserFilter;
import nl.saxion.e6.recondition.mapping.PageMapper;
import nl.saxion.e6.recondition.mapping.UserMapper;
import nl.saxion.e6.recondition.service.UserService;
import nl.saxion.e6.recondition.utils.Cursor;

@RequestScoped
public class UsersResource implements UsersApi {
  @Context private HttpServletRequest request;

  @Context private UriInfo uriInfo;

  @Inject private UserMapper userMapper;

  @Inject private PageMapper pageMapper;

  @Inject private UserService userService;

  @Override
  public Response getUser(String userId) {
    Response rsp = null;
    try {
      var domUser = userService.getUser(Long.valueOf(userId));
      //          "me".equals(userId)
      //              ? userService
      //                  .getUserByManagedIdentity(request.getUserPrincipal().getName())
      //                  .orElse(null)
      //              : userService.getUser(Long.valueOf(userId));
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
  public Response listUsers() {
    Response rsp = null;
    var users = userService.listUsers(null, new UserFilter(), new Cursor());
    rsp = Response.ok(pageMapper.mapUserPage(users)).build();
    return rsp;
  }

  @Override
  public Response updateUser(String userId, User user) {
    throw new UnsupportedOperationException("updateUser() is nNot implemented");
  }
}
