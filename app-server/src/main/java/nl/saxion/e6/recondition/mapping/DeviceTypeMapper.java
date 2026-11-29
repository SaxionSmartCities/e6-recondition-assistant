package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.mapping.annotations.DeviceFamilyMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.DeviceTypeMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.Shallow;
import org.mapstruct.IterableMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;

/**
 * This mapper defines the mapping from the domain DeviceType to the API DeviceType as defined by
 * OpenAPI.
 */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {DeviceFamilyMapper.class})
@DeviceTypeMapperQualifier
public interface DeviceTypeMapper {

  @Mapping(
      target = "deviceFamily",
      source = "deviceFamily",
      qualifiedBy = {DeviceFamilyMapperQualifier.class, Shallow.class})
  nl.saxion.e6.recondition.api.v1.model.DeviceType map(DeviceType source);

  @IterableMapping(qualifiedBy = Shallow.class)
  List<nl.saxion.e6.recondition.api.v1.model.DeviceType> mapList(List<DeviceType> source);

  @Shallow
  @Mapping(target = "serviceHubUrn", ignore = true)
  @Mapping(target = "deviceFamily", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.DeviceType mapShallow(DeviceType source);
}
