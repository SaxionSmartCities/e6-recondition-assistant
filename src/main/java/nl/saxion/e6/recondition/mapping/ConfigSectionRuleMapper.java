package nl.saxion.e6.recondition.mapping;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import nl.saxion.e6.recondition.domain.ConfigSectionRule;
import nl.saxion.e6.recondition.mapping.annotations.ConfigSectionRuleMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.RuleDefinitionMapperQualifier;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/** Mapper for ConfigSectionRule domain model to API model. */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {UserMapper.class, AuditMapper.class, RuleDefinitionMapper.class})
@ConfigSectionRuleMapperQualifier
public interface ConfigSectionRuleMapper {

  @Mapping(
      target = "ruleDefinition",
      source = "ruleDefinition",
      qualifiedBy = RuleDefinitionMapperQualifier.class)
  nl.saxion.e6.recondition.api.v1.model.ConfigSectionRule map(ConfigSectionRule source);

  default OffsetDateTime map(Instant instant) {
    return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
  }
}
