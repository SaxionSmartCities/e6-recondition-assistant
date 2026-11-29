package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.api.v1.ConfigurationPayloadsApi;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.ConfigurationService;

@RequestScoped
public class ConfigurationPayloadsResource implements ConfigurationPayloadsApi {
  @Inject private ConfigurationService configurationService;
  @Inject private SecurityIdentity securityIdentity;

  @RolesAllowed("administrator")
  @Override
  public Response getConfigurationPayload(Long configurationPayloadId) {
    if (!securityIdentity.isWorker()) {
      return Response.status(securityIdentity.isAnonymous() ? 401 : 403).build();
    }
    try {
      var payload = configurationService.getConfigurationPayloadById(configurationPayloadId);
      return Response.ok(payload.getPayload(), MediaType.APPLICATION_JSON_TYPE).build();
    } catch (NotFoundException e) {
      return Response.status(Response.Status.NOT_FOUND).build();
    }
  }
}