package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.mapping.annotations.Deep;
import nl.saxion.e6.recondition.mapping.annotations.OrganizationMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.Shallow;
import nl.saxion.e6.recondition.mapping.annotations.UserMapperQualifier;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * This mapper defines the mapping from the domain PagedResult to the API PagedResult as defined by
 * OpenAPI. One way only.
 *
 * @author Jaap Reitsma
 */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {JavaTimeMapper.class, OrganizationMapper.class})
@UserMapperQualifier
public interface UserMapper {

  // DOM --> API
  @Deep
  @Mapping(
      target = "organization",
      source = "organization"
      /*qualifiedBy = {OrganizationMapperQualifier.class, Shallow.class}*/)
  @Mapping(target = "removeRolesItem", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.User map(User source);

  @Shallow
  @Mapping(target = "id", ignore = true)
  @Mapping(target = "displayName", ignore = true)
  @Mapping(target = "issuer", ignore = true)
  @Mapping(
      target = "organization",
      source = "organization",
      qualifiedBy = {OrganizationMapperQualifier.class, Shallow.class})
  @Mapping(target = "removeRolesItem", ignore = true)
  @Mapping(target = "roles", ignore = true)
  @Mapping(target = "subject", ignore = true)
  @Mapping(target = "status", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.User mapShallow(User source);
}
