package nl.saxion.e6.recondition.resource.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import nl.saxion.e6.recondition.api.v1.DeviceTypesApi;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.ConfigurationService;
import org.hibernate.Hibernate;
import org.slf4j.Logger;

@RequestScoped
public class DeviceTypesResource implements DeviceTypesApi {

  @Inject private DeviceTypeDao deviceTypeDao;
  @Inject private ConfigurationService configurationService;
  @Inject private SecurityIdentity securityIdentity;
  @Inject private Logger logger;

  @Override
  public Response getEffectiveConfiguration(Long deviceTypeId) {
    logger.debug("Getting effective configuration for device type id {}", deviceTypeId);
    try {
      var deviceType =
          deviceTypeDao
              .find(deviceTypeId)
              .orElseThrow(() -> new NotFoundException("Device type not found: " + deviceTypeId));

      var user = securityIdentity.getRealUser();
      var organization = (user != null) ? user.getOrganization() : null;
      logger.debug("Organization initialized? {}", Hibernate.isInitialized(organization));
      var domPayload =
          configurationService.getEffectiveConfigurationPayload(deviceType, organization);
      var apiPayload = domPayload.getPayload();
      return Response.ok(apiPayload).build();
    } catch (NotFoundException e) {
      logger.warn("Configuration not found: {}", e.getMessage());
      return Response.status(Status.NOT_FOUND).build();
    } catch (Exception e) {
      logger.error("Error retrieving effective configuration", e);
      return Response.status(Status.INTERNAL_SERVER_ERROR).build();
    }
  }
}
