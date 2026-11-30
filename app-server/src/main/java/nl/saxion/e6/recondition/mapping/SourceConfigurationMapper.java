package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.service.dto.SourceConfiguration;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "cdi")
public interface SourceConfigurationMapper {
  @Mapping(target = "versionId", source = "id")
  @Mapping(target = "setId", source = "configurationSet.id")
  @Mapping(target = "displayName", source = "configurationSet.displayName")
  @Mapping(target = "scope", source = "configurationSet.scopeType")
  @Mapping(target = "organizationName", source = "configurationSet.organization.displayName")
  SourceConfiguration map(ConfigurationVersion version);
}