package nl.saxion.e6.recondition.mapping;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import nl.saxion.e6.recondition.domain.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.RuleDefinition;
import nl.saxion.e6.recondition.mapping.annotations.AuditMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.ConfigSectionRuleMapperQualifier;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * Mapper for ConfigSectionRule domain model to API model.
 */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {UserMapper.class, AuditMapper.class})
@ConfigSectionRuleMapperQualifier
public interface ConfigSectionRuleMapper {

  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  @Mapping(target = "ruleDefinition", source = "ruleDefinition")
  nl.saxion.e6.recondition.api.v1.model.ConfigSectionRule map(ConfigSectionRule source);

  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  nl.saxion.e6.recondition.api.v1.model.RuleDefinition map(RuleDefinition source);

  default OffsetDateTime map(Instant instant) {
    return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
  }
}
