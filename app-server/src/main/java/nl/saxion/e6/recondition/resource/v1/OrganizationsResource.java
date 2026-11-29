package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.api.v1.OrganizationsApi;
import nl.saxion.e6.recondition.mapping.OrganizationMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.OrganizationService;

@RequestScoped
public class OrganizationsResource implements OrganizationsApi {
  @Inject private SecurityIdentity securityIdentity;
  @Inject private OrganizationService organizationService;
  @Inject private OrganizationMapper organizationMapper;

  @RolesAllowed("administrator")
  @Override
  public Response listOrganizations() {
    return Response.ok(organizationService.listOrganizations().stream()
        .map(organizationMapper::map)
        .toList()).build();
  }
}