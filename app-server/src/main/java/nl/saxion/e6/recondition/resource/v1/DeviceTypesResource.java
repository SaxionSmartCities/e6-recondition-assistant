package nl.saxion.e6.recondition.resource.v1;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import nl.saxion.e6.recondition.api.v1.DeviceTypesApi;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.filter.DeviceTypeFilter;
import nl.saxion.e6.recondition.mapping.DeviceTypeMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.DeviceService;
import nl.saxion.e6.recondition.service.OrganizationService;
import nl.saxion.e6.recondition.service.WorkflowSnapshotResolver;
import nl.saxion.e6.recondition.utils.Cursor;
import org.slf4j.Logger;

import java.util.Collections;

@RequestScoped
public class DeviceTypesResource implements DeviceTypesApi {

  @Inject private DeviceService deviceService;
  @Inject private OrganizationService organizationService;
  @Inject private DeviceTypeMapper deviceTypeMapper;
  @Inject private WorkflowSnapshotResolver workflowSnapshotResolver;
  @Inject private SecurityIdentity securityIdentity;
  @Inject private ObjectMapper objectMapper;
  @Inject private Logger logger;

  public record PreviewSnapshotResponse(
      boolean preview, Long snapshotId, String schemaVersion, String checksum, WorkflowSnapshot snapshot) {}

  @RolesAllowed({"supervisor", "administrator"})
  @Override
  public Response createPreviewSnapshot(Long deviceTypeId) {
    if (securityIdentity.isAnonymous()) {
      return Response.status(Status.UNAUTHORIZED).build();
    }
    if (securityIdentity.isWorker()) {
      return Response.status(Status.FORBIDDEN).build();
    }
    var user = securityIdentity.getRealUser();
    if (user == null) {
      return Response.status(Status.UNAUTHORIZED).build();
    }
    if (user.getStatus() != UserStatusType.ACTIVE || user.getOrganization() == null
        || user.getOrganization().getId() == null || user.getRoles() == null
        || user.getRoles().stream().noneMatch(role -> "SUPERVISOR".equalsIgnoreCase(role)
            || "ADMINISTRATOR".equalsIgnoreCase(role))) {
      return Response.status(Status.FORBIDDEN).build();
    }
    try {
      var device = deviceService.findDeviceType(deviceTypeId)
          .orElseThrow(() -> new NotFoundException("Device type not found"));
      var stored = workflowSnapshotResolver.previewAndPersist(device, user.getOrganization());
      var snapshot = objectMapper.readValue(stored.getPayload(), WorkflowSnapshot.class);
      return Response.ok(new PreviewSnapshotResponse(true, stored.getId(), stored.getSchemaVersion(),
          stored.getChecksum(), snapshot)).build();
    } catch (jakarta.ws.rs.ForbiddenException e) {
      return Response.status(Status.FORBIDDEN).build();
    } catch (NotFoundException e) {
      return Response.status(Status.NOT_FOUND).build();
    } catch (IllegalArgumentException e) {
      logger.warn("Invalid preview configuration: {}", e.getMessage());
      return Response.status(422).build();
    } catch (Exception e) {
      logger.error("Error creating preview snapshot", e);
      return Response.status(Status.INTERNAL_SERVER_ERROR).build();
    }
  }

  @PermitAll
  @Override
  public Response getDeviceType(Long deviceTypeId) {
    try {
      var deviceTypeOpt = deviceService.findDeviceType(deviceTypeId);
      if (deviceTypeOpt.isEmpty()) {
        logger.warn("Device type not found: {}", deviceTypeId);
        return Response.status(Status.NOT_FOUND).build();
      }
      return Response.ok(deviceTypeMapper.mapShallow(deviceTypeOpt.get())).build();
    } catch (Exception e) {
      logger.error("Error retrieving device type with id {}", deviceTypeId, e);
      return Response.status(Status.INTERNAL_SERVER_ERROR).build();
    }
  }

  @RolesAllowed({"operator", "technician", "supervisor", "administrator"})
  @Override
  public Response searchDeviceTypes(String search, Integer familyId, Boolean availableOnly) {
    try {
      var filter = new DeviceTypeFilter();
      if (familyId != null) {
        filter.setDeviceFamily(new DeviceFamily(familyId));
      }
      if (search != null && !search.isBlank()) {
        filter.setSearch(search);
      }
      if (Boolean.TRUE.equals(availableOnly)) {
        var user = securityIdentity.isAnonymous() ? null : securityIdentity.getRealUser();
        var organization = user == null ? null : user.getOrganization();
        if (organization == null || organization.getId() == null) {
          return Response.ok(Collections.emptyList()).build();
        }
        filter.setAvailableToOrganizationId(organization.getId());
      }
      var paged =
          deviceService.getDeviceTypes(
              DeviceType.DEFAULT_GRAPH, filter, new Cursor());
      var results = paged.getData() != null ? paged.getData() : Collections.<DeviceType>emptyList();
      return Response.ok(deviceTypeMapper.mapList(results)).build();
    } catch (Exception e) {
      logger.error("Error searching device types", e);
      return Response.status(Status.INTERNAL_SERVER_ERROR).build();
    }
  }

  @RolesAllowed({"operator", "technician", "supervisor", "administrator", "service-worker"})
  @Override
  public Response getEffectiveConfiguration(Long deviceTypeId, Long organizationId) {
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
          : organizationService.findOrganization(organizationId).orElse(null);
      if (organization == null) {
        return Response.status(organizationId == null ? Status.FORBIDDEN : Status.NOT_FOUND).build();
      }
      var deviceType =
          deviceService
              .findDeviceType(deviceTypeId)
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
