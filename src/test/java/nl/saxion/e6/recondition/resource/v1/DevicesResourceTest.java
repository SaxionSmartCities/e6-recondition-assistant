package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.Response;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.mapping.ConfigurationPayloadMapper;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.recondition.service.ConfigurationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;

@ExtendWith(MockitoExtension.class)
class DevicesResourceTest {

  @Mock private DeviceTypeDao deviceTypeDao;
  @Mock private ConfigurationService configurationService;
  @Mock private SecurityIdentity securityIdentity;
  @Mock private ConfigurationPayloadMapper payloadMapper;
  @Mock private Logger logger;

  @InjectMocks private DevicesResource devicesResource;

  @Test
  void testGetEffectiveConfiguration_Success() throws NotFoundException {
    // Arrange
    Long deviceTypeId = 1L;
    DeviceType deviceType = new DeviceType();
    deviceType.setId(deviceTypeId);

    User user = new User();
    Organization organization = new Organization();
    user.setOrganization(organization);

    ConfigurationPayload domPayload = new ConfigurationPayload();
    nl.saxion.e6.recondition.api.v1.model.ConfigurationPayload apiPayload = 
        new nl.saxion.e6.recondition.api.v1.model.ConfigurationPayload();

    when(deviceTypeDao.find(deviceTypeId)).thenReturn(Optional.of(deviceType));
    when(securityIdentity.getRealUser()).thenReturn(user);
    when(configurationService.getEffectiveConfigurationPayload(deviceType, organization)).thenReturn(domPayload);
    when(payloadMapper.map(domPayload)).thenReturn(apiPayload);

    // Act
    Response response = devicesResource.getEffectiveConfiguration(deviceTypeId);

    // Assert
    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    assertNotNull(response.getEntity());
    assertEquals(apiPayload, response.getEntity());
  }

  @Test
  void testGetEffectiveConfiguration_DeviceTypeNotFound() {
    // Arrange
    Long deviceTypeId = 1L;
    when(deviceTypeDao.find(deviceTypeId)).thenReturn(Optional.empty());

    // Act
    Response response = devicesResource.getEffectiveConfiguration(deviceTypeId);

    // Assert
    assertEquals(Response.Status.NOT_FOUND.getStatusCode(), response.getStatus());
  }

  @Test
  void testGetEffectiveConfiguration_InternalServerError() {
    // Arrange
    Long deviceTypeId = 1L;
    when(deviceTypeDao.find(deviceTypeId)).thenThrow(new RuntimeException("Database error"));

    // Act
    Response response = devicesResource.getEffectiveConfiguration(deviceTypeId);

    // Assert
    assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), response.getStatus());
  }
}
