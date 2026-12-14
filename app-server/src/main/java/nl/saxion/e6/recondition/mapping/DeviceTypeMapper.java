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

  @IterableMapping(qualifiedBy = Shallow.class)
  List<nl.saxion.e6.recondition.api.v1.model.DeviceType> mapList(List<DeviceType> source);

  @Shallow
  @Mapping(target = "deviceFamilyId", source = "deviceFamily.id")
  nl.saxion.e6.recondition.api.v1.model.DeviceType mapShallow(DeviceType source);
}
