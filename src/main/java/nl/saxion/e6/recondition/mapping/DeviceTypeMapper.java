package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.mapping.annotations.DeviceTypeMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.Shallow;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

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

  @Mapping(target = "deviceFamily", source = "deviceFamily")
  nl.saxion.e6.recondition.api.v1.model.DeviceType map(DeviceType source);

  @Shallow
  @Mapping(target = "serviceHubUrn", ignore = true)
  @Mapping(target = "deviceFamily", source = "deviceFamily", qualifiedBy = Shallow.class)
  nl.saxion.e6.recondition.api.v1.model.DeviceType mapShallow(DeviceType source);
}
