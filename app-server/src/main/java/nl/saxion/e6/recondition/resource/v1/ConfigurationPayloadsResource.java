package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.api.v1.ConfigurationPayloadsApi;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.service.ConfigurationPayloadReadService;

@RequestScoped
public class ConfigurationPayloadsResource implements ConfigurationPayloadsApi {
  @Inject private ConfigurationPayloadReadService payloads;

  @RolesAllowed({"operator", "technician", "supervisor", "administrator"})
  @Override
  public Response getConfigurationPayload(Long configurationPayloadId) {
    try {
      var payload = payloads.read(configurationPayloadId);
      return Response.ok(payload.getPayload(), MediaType.APPLICATION_JSON_TYPE).build();
    } catch (NotFoundException e) {
      return Response.status(Response.Status.NOT_FOUND).build();
    }
  }
}