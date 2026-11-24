package nl.saxion.e6.recondition.resource.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.api.v1.OrganizationsApi;
import nl.saxion.e6.recondition.api.v1.model.OrganizationSummary;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;

@RequestScoped
public class OrganizationsResource implements OrganizationsApi {
  @Inject private SecurityIdentity securityIdentity;
  @Inject private OrganizationDao organizationDao;

  @Override
  public Response listOrganizations() {
    if (securityIdentity.isAnonymous() || securityIdentity.getRealUser() == null) {
      return Response.status(Response.Status.UNAUTHORIZED).build();
    }
    var user = securityIdentity.getRealUser();
    if (user.getStatus() != UserStatusType.ACTIVE
        || user.getRoles().stream().noneMatch("ADMINISTRATOR"::equalsIgnoreCase)) {
      return Response.status(Response.Status.FORBIDDEN).build();
    }
    return Response.ok(organizationDao.listAll().stream()
        .map(org -> new OrganizationSummary().id(org.getId()).displayName(org.getDisplayName()))
        .toList()).build();
  }
}