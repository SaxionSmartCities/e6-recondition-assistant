package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import jakarta.persistence.NoResultException;
import jakarta.ws.rs.core.Response;
import java.util.List;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.filter.DeviceFamilyFilter;
import nl.saxion.e6.recondition.mapping.DeviceFamilyMapper;
import nl.saxion.e6.recondition.service.DeviceService;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;

@ExtendWith(MockitoExtension.class)
class DeviceFamiliesResourceTest {

  @Mock private DeviceService deviceService;
  @Mock private DeviceFamilyMapper deviceFamilyMapper;
  @Mock private Logger logger;

  @InjectMocks private DeviceFamiliesResource deviceFamiliesResource;

  @Test
  void testGetDeviceFamily_Success() {
    // Arrange
    Long deviceFamilyId = 1L;
    DeviceFamily deviceFamily = new DeviceFamily();
    deviceFamily.setId(deviceFamilyId);
    nl.saxion.e6.recondition.api.v1.model.DeviceFamily apiFamily =
        new nl.saxion.e6.recondition.api.v1.model.DeviceFamily();
    apiFamily.setId(deviceFamilyId);

    when(deviceService.findDeviceFamily(deviceFamilyId)).thenReturn(deviceFamily);
    when(deviceFamilyMapper.map(deviceFamily)).thenReturn(apiFamily);

    // Act
    Response response = deviceFamiliesResource.getDeviceFamily(deviceFamilyId);

    // Assert
    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    assertEquals(apiFamily, response.getEntity());
  }

  @Test
  void testGetDeviceFamily_NotFound() {
    // Arrange
    Long deviceFamilyId = 1L;
    when(deviceService.findDeviceFamily(deviceFamilyId))
        .thenThrow(new NoResultException("Not found"));

    // Act
    Response response = deviceFamiliesResource.getDeviceFamily(deviceFamilyId);

    // Assert
    assertEquals(Response.Status.NOT_FOUND.getStatusCode(), response.getStatus());
  }

  @Test
  void testGetDeviceFamily_InternalServerError() {
    // Arrange
    Long deviceFamilyId = 1L;
    when(deviceService.findDeviceFamily(deviceFamilyId))
        .thenThrow(new RuntimeException("DB error"));

    // Act
    Response response = deviceFamiliesResource.getDeviceFamily(deviceFamilyId);

    // Assert
    assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), response.getStatus());
  }

  @Test
  void testSearchDeviceFamilies_Success() {
    // Arrange
    String eu6 = "WEEE-6";
    String eu10 = "WEEE-10";
    Boolean standardOnly = true;

    DeviceFamily deviceFamily = new DeviceFamily();
    deviceFamily.setId(1L);
    List<DeviceFamily> domainList = List.of(deviceFamily);

    nl.saxion.e6.recondition.api.v1.model.DeviceFamily apiFamily =
        new nl.saxion.e6.recondition.api.v1.model.DeviceFamily();
    apiFamily.setId(1L);
    List<nl.saxion.e6.recondition.api.v1.model.DeviceFamily> apiList = List.of(apiFamily);

    PagedResult<DeviceFamily> pagedResult = new PagedResult<>(domainList, 10, 0, 1L);

    when(deviceService.getDeviceFamilies(eq(null), any(DeviceFamilyFilter.class), any()))
        .thenReturn(pagedResult);
    when(deviceFamilyMapper.mapList(domainList)).thenReturn(apiList);

    // Act
    Response response =
        deviceFamiliesResource.searchDeviceFamilies(eu6, eu10, standardOnly);

    // Assert
    assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
    assertEquals(apiList, response.getEntity());
  }

  @Test
  void testSearchDeviceFamilies_InternalServerError() {
    // Arrange
    when(deviceService.getDeviceFamilies(eq(null), any(DeviceFamilyFilter.class), any()))
        .thenThrow(new RuntimeException("DB error"));

    // Act
    Response response =
        deviceFamiliesResource.searchDeviceFamilies("error", null, null);

    // Assert
    assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), response.getStatus());
  }
}
