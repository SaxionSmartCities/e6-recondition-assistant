package nl.saxion.e6.recondition.mapping;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import nl.saxion.e6.recondition.domain.ConfigurationVersion;
import nl.saxion.e6.recondition.mapping.annotations.AuditMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.ConfigurationSectionMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.ConfigurationSetMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.ConfigurationVersionMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.UserMapperQualifier;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * This mapper defines the mapping from the domain ConfigurationVersion to the API
 * ConfigurationVersion as defined by OpenAPI.
 */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {
      UserMapper.class,
      ConfigurationSetMapper.class,
      ConfigurationSectionMapper.class,
      AuditMapper.class
    })
@ConfigurationVersionMapperQualifier
public interface ConfigurationVersionMapper {

  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  @Mapping(
      target = "configurationSet",
      source = "configurationSet",
      qualifiedBy = ConfigurationSetMapperQualifier.class)
  @Mapping(
      target = "configurationSections",
      source = "configurationSections",
      qualifiedBy = ConfigurationSectionMapperQualifier.class)
  @Mapping(target = "approvedBy", source = "approvedBy", qualifiedBy = UserMapperQualifier.class)
  @Mapping(target = "removeConfigurationSectionsItem", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion map(ConfigurationVersion source);

  default OffsetDateTime mapInstant(Instant instant) {
    return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
  }
}
