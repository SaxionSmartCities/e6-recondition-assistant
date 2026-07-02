package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.RuleDefinition;
import nl.saxion.e6.recondition.mapping.annotations.AuditMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.RuleDefinitionMapperQualifier;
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
    uses = {UserMapper.class, AuditMapper.class, JavaTimeMapper.class})
@RuleDefinitionMapperQualifier
public interface RuleDefinitionMapper {

  @Mapping(target = "id", source = "id")
  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  @Mapping(target = "sortOrder", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.RuleDefinition map(RuleDefinition source);
}
