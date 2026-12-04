package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import nl.saxion.e6.recondition.api.v1.DeviceTypesApi;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.filter.DeviceTypeFilter;
import nl.saxion.e6.recondition.mapping.DeviceTypeMapper;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.DeviceService;
import nl.saxion.e6.recondition.service.WorkflowSnapshotResolver;
import nl.saxion.e6.recondition.utils.Cursor;
import org.slf4j.Logger;

import java.util.Collections;
import java.util.List;

@RequestScoped
public class DeviceTypesResource implements DeviceTypesApi {

  @Inject private DeviceTypeDao deviceTypeDao;
  @Inject private OrganizationDao organizationDao;
  @Inject private DeviceService deviceService;
  @Inject private DeviceTypeMapper deviceTypeMapper;
  @Inject private WorkflowSnapshotResolver workflowSnapshotResolver;
  @Inject private SecurityIdentity securityIdentity;
  @Inject private Logger logger;

  @PermitAll
  @Override
  public Response getDeviceType(Long deviceTypeId) {
    logger.debug("Getting device type id {}", deviceTypeId);
    try {
      var deviceTypeOpt = deviceService.findDeviceType(deviceTypeId);
      if (deviceTypeOpt.isEmpty()) {
        logger.warn("Device type not found: {}", deviceTypeId);
        return Response.status(Status.NOT_FOUND).build();
      }
      return Response.ok(deviceTypeMapper.map(deviceTypeOpt.get())).build();
    } catch (Exception e) {
      logger.error("Error retrieving device type with id {}", deviceTypeId, e);
      return Response.status(Status.INTERNAL_SERVER_ERROR).build();
    }
  }

  @PermitAll
  @Override
  public Response searchDeviceTypes(String search, Integer familyId) {
    logger.debug("Searching device types with query {} and family id {}", search, familyId);
    try {
      var filter = new DeviceTypeFilter();
      if (familyId != null) {
        filter.setDeviceFamily(new DeviceFamily(familyId));
      }
      List<DeviceType> results;
      if (search != null && !search.isBlank()) {
        filter.setSearch(search);
      }
      var paged =
          deviceService.getDeviceTypes(
              DeviceType.DEFAULT_GRAPH, filter, new Cursor());
      results = paged.getData() != null ? paged.getData() : Collections.emptyList();
      return Response.ok(deviceTypeMapper.mapList(results)).build();
    } catch (Exception e) {
      logger.error("Error searching device types", e);
      return Response.status(Status.INTERNAL_SERVER_ERROR).build();
    }
  }

  @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
  @Override
  public Response getEffectiveConfiguration(Long deviceTypeId, Long organizationId) {
    logger.debug("Getting effective configuration for device type id {}", deviceTypeId);
    try {
      boolean worker = securityIdentity.isWorker();
      if (!worker && (securityIdentity.isAnonymous() || securityIdentity.getRealUser() == null)) {
        return Response.status(Status.UNAUTHORIZED).build();
      }
      var user = worker ? null : securityIdentity.getRealUser();
      if (!worker && user.getStatus() != UserStatusType.ACTIVE) {
        return Response.status(Status.FORBIDDEN).build();
      }
      if (!worker && organizationId != null && user.getRoles().stream().noneMatch("ADMINISTRATOR"::equalsIgnoreCase)) {
        return Response.status(Status.FORBIDDEN).build();
      }
      if ((worker && organizationId == null) || (organizationId != null && organizationId <= 0)) {
        return Response.status(Status.BAD_REQUEST).build();
      }
      var organization = organizationId == null ? user.getOrganization()
          : organizationDao.find(organizationId).orElse(null);
      if (organization == null) {
        return Response.status(organizationId == null ? Status.FORBIDDEN : Status.NOT_FOUND).build();
      }
      var deviceType =
          deviceTypeDao
              .find(deviceTypeId)
              .orElseThrow(() -> new NotFoundException("Device type not found: " + deviceTypeId));

      var domPayload =
          workflowSnapshotResolver.resolveAndPersist(deviceType, organization);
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
