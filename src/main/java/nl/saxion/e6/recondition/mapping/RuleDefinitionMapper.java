package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.RuleDefinition;
import nl.saxion.e6.recondition.mapping.annotations.AuditMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.Deep;
import nl.saxion.e6.recondition.mapping.annotations.OrganizationMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.RuleDefinitionMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.Shallow;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * This mapper defines the mapping from the domain RuleDefinition to the API RuleDefinition as
 * defined by OpenAPI.
 */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {UserMapper.class, AuditMapper.class, OrganizationMapper.class})
@RuleDefinitionMapperQualifier
public interface RuleDefinitionMapper {

  @Deep
  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  @Mapping(
      target = "organization",
      source = "organization",
      qualifiedBy = {OrganizationMapperQualifier.class, Shallow.class})
  @Mapping(target = "sortOrder", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.RuleDefinition map(RuleDefinition source);

  @Shallow
  @Mapping(target = "audit", ignore = true)
  @Mapping(target = "deviceFamily", ignore = true)
  @Mapping(target = "global", ignore = true)
  @Mapping(target = "organization", ignore = true)
  @Mapping(target = "sortOrder", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.RuleDefinition mapShallow(RuleDefinition source);
}
