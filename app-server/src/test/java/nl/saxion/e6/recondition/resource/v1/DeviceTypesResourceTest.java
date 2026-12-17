package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.core.Response;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.mapping.DeviceTypeMapper;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.DeviceService;
import nl.saxion.e6.recondition.service.OrganizationService;
import nl.saxion.e6.recondition.service.WorkflowSnapshotResolver;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeviceTypesResourceTest {

  @Test
  void effectiveConfigurationDeclaresWorkerAndHumanContainerRoles() throws Exception {
    var method = DeviceTypesResource.class.getMethod("getEffectiveConfiguration", Long.class, Long.class);
    var roles = List.of(method.getAnnotation(RolesAllowed.class).value());
    assertTrue(roles.containsAll(List.of("service-worker", "operator", "technician", "supervisor", "administrator")));
  }

  @Mock private OrganizationService organizationService;
  @Mock private DeviceService deviceService;
  @Mock private DeviceTypeMapper deviceTypeMapper;
  @Mock private WorkflowSnapshotResolver workflowSnapshotResolver;
  @Mock private SecurityIdentity securityIdentity;
  @Mock private Logger logger;

  @InjectMocks private DeviceTypesResource devicesResource;


  @Test
  void testGetDeviceType_Success() {
    // Arrange
    Long deviceTypeId = 1L;
    DeviceType deviceType = new DeviceType();
    deviceType.setId(deviceTypeId);
    nl.saxion.e6.recondition.api.v1.model.DeviceType apiType =
        new nl.saxion.e6.recondition.api.v1.model.DeviceType();
    apiType.setId(deviceTypeId);

    when(deviceService.findDeviceType(deviceTypeId)).thenReturn(Optional.of(deviceType));
    when(deviceTypeMapper.mapShallow(deviceType)).thenReturn(apiType);

    // Act
    Response response = devicesResource.getDeviceType(deviceTypeId);

    // Assert
    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    assertEquals(apiType, response.getEntity());
  }

  @Test
  void testGetDeviceType_NotFound() {
    // Arrange
    Long deviceTypeId = 1L;
    when(deviceService.findDeviceType(deviceTypeId)).thenReturn(Optional.empty());

    // Act
    Response response = devicesResource.getDeviceType(deviceTypeId);

    // Assert
    assertEquals(Response.Status.NOT_FOUND.getStatusCode(), response.getStatus());
  }

  @Test
  void testGetDeviceType_InternalServerError() {
    // Arrange
    Long deviceTypeId = 1L;
    when(deviceService.findDeviceType(deviceTypeId)).thenThrow(new RuntimeException("DB error"));

    // Act
    Response response = devicesResource.getDeviceType(deviceTypeId);

    // Assert
    assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), response.getStatus());
  }

  @Test
  void testSearchDeviceTypes_WithSearchTerm() {
    // Arrange
    String search = "washer";
    DeviceType deviceType = new DeviceType();
    deviceType.setId(1L);
    List<DeviceType> domainList = List.of(deviceType);
    nl.saxion.e6.recondition.api.v1.model.DeviceType apiType =
        new nl.saxion.e6.recondition.api.v1.model.DeviceType();
    apiType.setId(1L);
    List<nl.saxion.e6.recondition.api.v1.model.DeviceType> apiList = List.of(apiType);

    PagedResult<DeviceType> pagedResult = new PagedResult<>(domainList, 10, 0, 1L);
    when(deviceService.getDeviceTypes(eq(DeviceType.DEFAULT_GRAPH), any(), any()))
        .thenReturn(pagedResult);
    when(deviceTypeMapper.mapList(domainList)).thenReturn(apiList);

    // Act
    Response response = devicesResource.searchDeviceTypes(search, null, null);

    // Assert
    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    assertEquals(apiList, response.getEntity());
  }

  @Test
  void testSearchDeviceTypes_NoSearchTerm() {
    // Arrange
    DeviceType deviceType = new DeviceType();
    deviceType.setId(1L);
    List<DeviceType> domainList = List.of(deviceType);
    nl.saxion.e6.recondition.api.v1.model.DeviceType apiType =
        new nl.saxion.e6.recondition.api.v1.model.DeviceType();
    apiType.setId(1L);
    List<nl.saxion.e6.recondition.api.v1.model.DeviceType> apiList = List.of(apiType);
    PagedResult<DeviceType> pagedResult = new PagedResult<>(domainList, 10, 0, 1L);

    when(deviceService.getDeviceTypes(eq(DeviceType.DEFAULT_GRAPH), any(), any()))
        .thenReturn(pagedResult);
    when(deviceTypeMapper.mapList(domainList)).thenReturn(apiList);

    // Act
    Response response = devicesResource.searchDeviceTypes(null, null, null);

    // Assert
    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    assertEquals(apiList, response.getEntity());
  }

  @Test
  void testSearchDeviceTypes_InternalServerError() {
    // Arrange
    when(deviceService.getDeviceTypes(eq(DeviceType.DEFAULT_GRAPH), any(), any()))
        .thenThrow(new RuntimeException("DB error"));

    // Act
    Response response = devicesResource.searchDeviceTypes("error", null, null);

    // Assert
    assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), response.getStatus());
  }

  @Test
  void testSearchDeviceTypes_AvailableOnly_FiltersResults() throws Exception {
    // Arrange
    DeviceType dt1 = new DeviceType();
    dt1.setId(1L);
    List<DeviceType> domainList = List.of(dt1);

    nl.saxion.e6.recondition.api.v1.model.DeviceType apiType1 =
        new nl.saxion.e6.recondition.api.v1.model.DeviceType();
    apiType1.setId(1L);

    User user = new User();
    Organization org = new Organization();
    org.setId(10L);
    user.setOrganization(org);

    when(securityIdentity.isAnonymous()).thenReturn(false);
    when(securityIdentity.getRealUser()).thenReturn(user);
    when(deviceService.getDeviceTypes(
            eq(DeviceType.DEFAULT_GRAPH),
            argThat(f -> java.util.Objects.equals(f.getAvailableToOrganizationId(), 10L)),
            any()))
        .thenReturn(new PagedResult<>(domainList, 10, 0, 1L));
    when(deviceTypeMapper.mapList(domainList)).thenReturn(List.of(apiType1));

    // Act
    Response response = devicesResource.searchDeviceTypes(null, null, true);

    // Assert
    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    assertEquals(List.of(apiType1), response.getEntity());
  }

  @Test
  void testSearchDeviceTypes_AvailableOnly_NoOrganizationReturnsEmpty() {
    // Arrange
    when(securityIdentity.isAnonymous()).thenReturn(true);

    // Act
    Response response = devicesResource.searchDeviceTypes(null, null, true);

    // Assert
    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    assertEquals(List.of(), response.getEntity());
  }

  @Test
  void testGetEffectiveConfiguration_Success() throws NotFoundException {
    // Arrange
    Long deviceTypeId = 1L;
    DeviceType deviceType = new DeviceType();
    deviceType.setId(deviceTypeId);

    User user = new User();
    user.setStatus(UserStatusType.ACTIVE);
    Organization organization = new Organization();
    user.setOrganization(organization);

    ConfigurationPayload domPayload = new ConfigurationPayload();
    String jsonConfig = "{\"formatVersion\":3,\"sourceConfigurations\":[{\"id\":3,"
        + "\"versionNumber\":1,\"status\":\"PUBLISHED\",\"configurationSet\":{\"id\":2,\"displayName\":\"café\",\"scopeType\":\"GLOBAL\"}}],\"sections\":[]}";
    domPayload.setPayload(jsonConfig);
    when(deviceService.findDeviceType(deviceTypeId)).thenReturn(Optional.of(deviceType));
    when(securityIdentity.getRealUser()).thenReturn(user);
    when(workflowSnapshotResolver.resolveAndPersist(deviceType, organization))
        .thenReturn(domPayload);

    // Act
    Response response = devicesResource.getEffectiveConfiguration(deviceTypeId, null);

    // Assert
    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    assertNotNull(response.getEntity());
    assertEquals(jsonConfig, response.getEntity());
  }

  @Test
  void testGetEffectiveConfiguration_DeviceTypeNotFound() {
    // Arrange
    Long deviceTypeId = 1L;
    User user = new User();
    user.setStatus(UserStatusType.ACTIVE);
    user.setOrganization(new Organization());
    when(securityIdentity.getRealUser()).thenReturn(user);
    when(deviceService.findDeviceType(deviceTypeId)).thenReturn(Optional.empty());

    // Act
    Response response = devicesResource.getEffectiveConfiguration(deviceTypeId, null);

    // Assert
    assertEquals(Response.Status.NOT_FOUND.getStatusCode(), response.getStatus());
  }

  @Test
  void testGetEffectiveConfiguration_InternalServerError() {
    // Arrange
    Long deviceTypeId = 1L;
    User user = new User();
    user.setStatus(UserStatusType.ACTIVE);
    user.setOrganization(new Organization());
    when(securityIdentity.getRealUser()).thenReturn(user);
    when(deviceService.findDeviceType(deviceTypeId)).thenThrow(new RuntimeException("Database error"));

    // Act
    Response response = devicesResource.getEffectiveConfiguration(deviceTypeId, null);

    // Assert
    assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), response.getStatus());
  }

  @Test
  void effectiveConfigurationAuthorizationAndValidation() {
    when(securityIdentity.isAnonymous()).thenReturn(true, false);
    assertEquals(401, devicesResource.getEffectiveConfiguration(1L, null).getStatus());
    User user = new User();
    user.setStatus(UserStatusType.ACTIVE);
    user.setOrganization(new Organization());
    when(securityIdentity.getRealUser()).thenReturn(user);
    assertEquals(403, devicesResource.getEffectiveConfiguration(1L, 3L).getStatus());
    user.setRoles(java.util.Set.of("ADMINISTRATOR"));
    assertEquals(400, devicesResource.getEffectiveConfiguration(1L, 0L).getStatus());
    when(organizationService.findOrganization(3L)).thenReturn(Optional.empty());
    assertEquals(404, devicesResource.getEffectiveConfiguration(1L, 3L).getStatus());
    user.setStatus(UserStatusType.DISABLED);
    assertEquals(403, devicesResource.getEffectiveConfiguration(1L, 3L).getStatus());
  }

  @Test
  void administratorPreviewUsesSelectedOrganization() throws NotFoundException {
    User user = new User();
    user.setStatus(UserStatusType.ACTIVE);
    user.setRoles(java.util.Set.of("ADMINISTRATOR"));
    Organization selected = new Organization();
    DeviceType device = new DeviceType();
    ConfigurationPayload payload = new ConfigurationPayload();
    payload.setPayload("selected");
    when(securityIdentity.getRealUser()).thenReturn(user);
    when(organizationService.findOrganization(3L)).thenReturn(Optional.of(selected));
    when(deviceService.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(workflowSnapshotResolver.resolveAndPersist(device, selected)).thenReturn(payload);
    assertEquals("selected", devicesResource.getEffectiveConfiguration(1L, 3L).getEntity());
  }

  @Test
  void workerRequiresAndUsesSelectedOrganization() throws NotFoundException {
    when(securityIdentity.isWorker()).thenReturn(true);
    assertEquals(400, devicesResource.getEffectiveConfiguration(1L, null).getStatus());
    assertEquals(400, devicesResource.getEffectiveConfiguration(1L, -1L).getStatus());
    when(organizationService.findOrganization(4L)).thenReturn(Optional.empty());
    assertEquals(404, devicesResource.getEffectiveConfiguration(1L, 4L).getStatus());
    Organization selected = new Organization();
    DeviceType device = new DeviceType();
    ConfigurationPayload payload = new ConfigurationPayload();
    payload.setPayload("worker configuration");
    when(organizationService.findOrganization(3L)).thenReturn(Optional.of(selected));
    when(deviceService.findDeviceType(1L)).thenReturn(Optional.of(device));
    when(workflowSnapshotResolver.resolveAndPersist(device, selected)).thenReturn(payload);
    assertEquals("worker configuration", devicesResource.getEffectiveConfiguration(1L, 3L).getEntity());
  }
}
