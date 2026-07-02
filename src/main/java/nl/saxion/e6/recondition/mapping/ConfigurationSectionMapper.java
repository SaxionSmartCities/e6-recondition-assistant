package nl.saxion.e6.recondition.mapping;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import nl.saxion.e6.recondition.domain.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.ConfigurationSection;
import nl.saxion.e6.recondition.mapping.annotations.AuditMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.ConfigurationSectionMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.UserMapperQualifier;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * This mapper defines the mapping from the domain ConfigurationSection to the API
 * ConfigurationSection as defined by OpenAPI.
 */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {UserMapper.class, AuditMapper.class, ConfigSectionRuleMapper.class})
@ConfigurationSectionMapperQualifier
public interface ConfigurationSectionMapper {

  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  @Mapping(target = "rules", source = "rules")
  nl.saxion.e6.recondition.api.v1.model.ConfigurationSection map(ConfigurationSection source);

  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  nl.saxion.e6.recondition.api.v1.model.ConfigSectionDefinition map(ConfigSectionDefinition source);

  default OffsetDateTime map(Instant instant) {
    return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
  }
}
