package nl.saxion.e6.recondition.security;

import jakarta.inject.Inject;
import jakarta.security.enterprise.identitystore.openid.AccessToken;
import jakarta.security.enterprise.identitystore.openid.OpenIdContext;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.security.Principal;

import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.exceptions.BadRequestException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.service.UserService;
import org.slf4j.Logger;

/** Filter to track the calling user. The SecurityIdentity is attached to a ThreadLocal. */
@WebFilter(
    urlPatterns = "/api/*",
    filterName = "securityIdentityFilter",
    description = "Track the calling user, if authenticated")
public class SecurityIdentityFilter implements Filter {
  @Inject private Logger logger;

  @Inject private UserService userService;

  @Inject
  OpenIdContext openIdContext;

  private SecurityIdentity getSecurityIdentityFromHttpRequest(HttpServletRequest request) {
    AccessToken token = openIdContext != null ? openIdContext.getAccessToken() : null;
    Principal principal = request.getUserPrincipal();
    SecurityIdentity si = new AppSecurityIdentity(principal, token);
    if (!si.isAnonymous()) {
      var user = si.getRealUser();
      var dbUser =
          userService
              .getUserByIssuerSubject(user.getIssuer(), user.getSubject())
              .orElse(user);
      if (dbUser.isNew()) {
        dbUser = createUser(dbUser);
        si.getRealUser().setId(dbUser.getId());
      }
      if (!si.getRealUser().isSame(dbUser)) {
        updateUser(si.getRealUser());
      }
      ActiveUser.track(si);
    } else {
      ActiveUser.track(null);
    }
    if (logger.isDebugEnabled()) {
      logger.debug("ThreadLocal security identity: " + si);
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

  private void updateUser(User u) {
    try {
      userService.updateUser(u);
    } catch (NotFoundException e) {
      throw new IllegalStateException(e);
    }
  }

  @Override
  public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
      throws IOException, ServletException {
    try {
      ActiveUser.track(getSecurityIdentityFromHttpRequest((HttpServletRequest) request));
      chain.doFilter(request, response);
    } finally {
      ActiveUser.untrack();
    }
  }
}
