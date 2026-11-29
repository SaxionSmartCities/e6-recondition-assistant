package nl.saxion.e6.recondition.resource.v1;

import jakarta.annotation.security.PermitAll;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.persistence.NoResultException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import java.util.Collections;
import java.util.List;
import nl.saxion.e6.recondition.api.v1.DeviceFamiliesApi;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.filter.DeviceFamilyFilter;
import nl.saxion.e6.recondition.mapping.DeviceFamilyMapper;
import nl.saxion.e6.recondition.service.DeviceService;
import nl.saxion.e6.recondition.utils.Cursor;
import org.slf4j.Logger;

@PermitAll
@RequestScoped
public class DeviceFamiliesResource implements DeviceFamiliesApi {

  @Inject private DeviceService deviceService;
  @Inject private DeviceFamilyMapper deviceFamilyMapper;
  @Inject private Logger logger;

  @Override
  public Response getDeviceFamily(Long deviceFamilyId) {
    logger.debug("Getting device family id {}", deviceFamilyId);
    try {
      var family = deviceService.findDeviceFamily(deviceFamilyId);
      return Response.ok(deviceFamilyMapper.map(family)).build();
    } catch (NoResultException e) {
      logger.warn("Device family not found: {}", deviceFamilyId);
      return Response.status(Status.NOT_FOUND).build();
    } catch (Exception e) {
      logger.error("Error retrieving device family with id {}", deviceFamilyId, e);
      return Response.status(Status.INTERNAL_SERVER_ERROR).build();
    }
  }

  @Override
  public Response searchDeviceFamilies(
      String categoryEu6, String categoryEu10, Boolean standardOnly) {
    logger.debug(
        "Searching device families with eu6: {}, eu10: {}, standardOnly: {}",
        categoryEu6,
        categoryEu10,
        standardOnly);
    try {
      var filter = new DeviceFamilyFilter();
      filter.setCategoryEu6(categoryEu6);
      filter.setCategoryEu10(categoryEu10);
      if (standardOnly != null) {
        filter.setStandardOnly(standardOnly);
      }
      var paged = deviceService.getDeviceFamilies(null, filter, new Cursor());
      List<DeviceFamily> results =
          paged.getData() != null ? paged.getData() : Collections.emptyList();
      return Response.ok(deviceFamilyMapper.mapList(results)).build();
    } catch (Exception e) {
      logger.error("Error searching device families", e);
      return Response.status(Status.INTERNAL_SERVER_ERROR).build();
    }
  }
}
