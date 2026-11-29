package nl.saxion.e6.recondition.mapping;

import java.util.List;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.mapping.annotations.Deep;
import nl.saxion.e6.recondition.mapping.annotations.DeviceFamilyMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.Shallow;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * This mapper defines the mapping from the domain DeviceFamily to the API DeviceFamily as defined
 * by OpenAPI.
 */
@Mapper(unmappedSourcePolicy = ReportingPolicy.IGNORE, unmappedTargetPolicy = ReportingPolicy.WARN)
@DeviceFamilyMapperQualifier
public interface DeviceFamilyMapper {

  @Deep
  nl.saxion.e6.recondition.api.v1.model.DeviceFamily map(DeviceFamily source);

  List<nl.saxion.e6.recondition.api.v1.model.DeviceFamily> mapList(List<DeviceFamily> source);

  @Shallow
  @Mapping(target = "explanation", ignore = true)
  @Mapping(target = "categoryEu6", ignore = true)
  @Mapping(target = "categoryEu10", ignore = true)
  @Mapping(target = "standard", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.DeviceFamily mapShallow(DeviceFamily source);
}
