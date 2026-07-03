package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.ConfigurationVersion;
import nl.saxion.e6.recondition.mapping.annotations.ConfigurationSectionMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.ConfigurationVersionMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.EffectiveConfiguration;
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
      AuditMapper.class,
      JavaTimeMapper.class
    })
@ConfigurationVersionMapperQualifier
public interface ConfigurationVersionMapper {
  //  @Deep
  //  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  //  @Mapping(
  //      target = "configurationSet",
  //      source = "configurationSet",
  //      qualifiedBy = { ConfigurationSetMapperQualifier.class, Deep.class })
  //  @Mapping(
  //      target = "configurationSections",
  //      source = "configurationSections",
  //      qualifiedBy = { ConfigurationSectionMapperQualifier.class, Deep.class })
  //  @Mapping(target = "approvedBy", source = "approvedBy", qualifiedBy =
  // UserMapperQualifier.class)
  //  @Mapping(target = "removeConfigurationSectionsItem", ignore = true)
  //  nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion map(ConfigurationVersion source);

  @EffectiveConfiguration
  @Mapping(target = "audit", ignore = true)
  @Mapping(target = "approvedBy", ignore = true)
  @Mapping(target = "approvedAt", ignore = true)
  @Mapping(target = "changeSummary", ignore = true)
  @Mapping(
      target = "configurationSet",
      source = "configurationSet",
      qualifiedBy = EffectiveConfiguration.class)
  @Mapping(
      target = "configurationSections",
      source = "configurationSections",
      qualifiedBy = ConfigurationSectionMapperQualifier.class)
  @Mapping(target = "effectiveFrom", ignore = true)
  @Mapping(target = "effectiveTo", ignore = true)
  @Mapping(target = "publishedAt", ignore = true)
  @Mapping(target = "removeConfigurationSectionsItem", ignore = true)
  @Mapping(target = "status", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion mapEffectiveConfiguration(
      ConfigurationVersion source);
}
