package nl.saxion.e6.recondition.mapping;

import jakarta.inject.Inject;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import nl.saxion.e6.recondition.domain.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.ConfigurationSection;
import nl.saxion.e6.recondition.mapping.annotations.AuditMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.ConfigurationSectionMapperQualifier;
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
    uses = {UserMapper.class, AuditMapper.class, RuleDefinitionMapper.class})
@ConfigurationSectionMapperQualifier
public abstract class ConfigurationSectionMapper {

  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  @Mapping(target = "rules", source = "rules")
  public abstract nl.saxion.e6.recondition.api.v1.model.ConfigurationSection map(
      ConfigurationSection source);

  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  public abstract nl.saxion.e6.recondition.api.v1.model.ConfigSectionDefinition map(
      ConfigSectionDefinition source);

  @Inject protected RuleDefinitionMapper ruleDefinitionMapper;

  protected List<nl.saxion.e6.recondition.api.v1.model.RuleDefinition> mapRules(
      List<ConfigSectionRule> rules) {
    if (rules == null) {
      return null;
    }
    return rules.stream()
        .sorted(Comparator.comparing(ConfigSectionRule::getSortOrder))
        .map(
            link -> {
              nl.saxion.e6.recondition.api.v1.model.RuleDefinition apiRule =
                  ruleDefinitionMapper.map(link.getRuleDefinition());
              apiRule.setSortOrder(link.getSortOrder());
              return apiRule;
            })
        .collect(Collectors.toList());
  }

  public OffsetDateTime mapInstant(Instant instant) {
    return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
  }
}
