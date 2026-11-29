package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.mapping.annotations.OrganizationMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.Shallow;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * This mapper defines the mapping from the domain Organization to the API Organization as defined
 * by OpenAPI.
 */
@Mapper(unmappedSourcePolicy = ReportingPolicy.IGNORE, unmappedTargetPolicy = ReportingPolicy.WARN)
@OrganizationMapperQualifier
public interface OrganizationMapper {

  nl.saxion.e6.recondition.api.v1.model.Organization map(Organization source);

  @Shallow
  @Mapping(target = "code", ignore = true)
  @Mapping(target = "emailDomain", ignore = true)
  @Mapping(target = "status", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.Organization mapShallow(Organization source);
}
