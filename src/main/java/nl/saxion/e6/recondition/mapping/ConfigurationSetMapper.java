package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.ConfigurationSet;
import nl.saxion.e6.recondition.mapping.annotations.AuditMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.ConfigurationSetMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.UserMapperQualifier;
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
    uses = {UserMapper.class, AuditMapper.class})
@ConfigurationSetMapperQualifier
public interface ConfigurationSetMapper {

  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  nl.saxion.e6.recondition.api.v1.model.ConfigurationSet map(ConfigurationSet source);
}
