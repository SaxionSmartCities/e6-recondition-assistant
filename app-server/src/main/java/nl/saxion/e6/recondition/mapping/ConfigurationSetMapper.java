package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.mapping.annotations.AuditMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.ConfigurationSetMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.Deep;
import nl.saxion.e6.recondition.mapping.annotations.DeviceTypeMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.EffectiveConfiguration;
import nl.saxion.e6.recondition.mapping.annotations.OrganizationMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.Shallow;
import nl.saxion.e6.recondition.mapping.annotations.TraceConfiguration;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * This mapper defines the mapping from the domain ConfigurationSet to the API ConfigurationSet as
 * defined by OpenAPI.
 */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {
      UserMapper.class,
      AuditMapper.class,
      JavaTimeMapper.class,
      DeviceTypeMapper.class,
      OrganizationMapper.class
    })
@ConfigurationSetMapperQualifier
public interface ConfigurationSetMapper {

  @Deep
  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  @Mapping(
      target = "deviceType",
      source = "deviceType",
      qualifiedBy = {DeviceTypeMapperQualifier.class, Shallow.class})
  @Mapping(
      target = "organization",
      source = "organization",
      qualifiedBy = {OrganizationMapperQualifier.class, Shallow.class})
  nl.saxion.e6.recondition.api.v1.model.ConfigurationSet map(ConfigurationSet source);

  @EffectiveConfiguration
  @Mapping(target = "audit", ignore = true)
  @Mapping(target = "deviceType", source = "deviceType", qualifiedBy = Shallow.class)
  @Mapping(target = "id", ignore = true)
  @Mapping(target = "organization", ignore = true)
  @Mapping(target = "scopeType", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.ConfigurationSet mapEffectiveConfiguration(
      ConfigurationSet source);

  @TraceConfiguration
  @Mapping(target = "audit", ignore = true)
  @Mapping(target = "deviceType", ignore = true)
  @Mapping(target = "organization", source = "organization", qualifiedBy = Shallow.class)
  nl.saxion.e6.recondition.api.v1.model.ConfigurationSet mapTraceConfiguration(
      ConfigurationSet source);
}
