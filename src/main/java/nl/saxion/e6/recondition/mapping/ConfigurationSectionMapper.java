package nl.saxion.e6.recondition.mapping;

import jakarta.inject.Inject;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import nl.saxion.e6.recondition.domain.ConfigSectionDefinition;
import nl.saxion.e6.recondition.domain.ConfigSectionRule;
import nl.saxion.e6.recondition.domain.ConfigurationSection;
import nl.saxion.e6.recondition.mapping.annotations.ConfigurationSectionMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.OrganizationMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.Shallow;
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
    uses = {
      UserMapper.class,
      AuditMapper.class,
      RuleMapper.class,
      JavaTimeMapper.class,
      OrganizationMapper.class
    })
@ConfigurationSectionMapperQualifier
public abstract class ConfigurationSectionMapper {

  @Mapping(target = "audit", ignore = true)
  @Mapping(target = "overrideMode", ignore = true)
  @Mapping(target = "removeRulesItem", ignore = true)
  @Mapping(target = "required", ignore = true)
  @Mapping(target = "rules", ignore = true)
  public abstract nl.saxion.e6.recondition.api.v1.model.ConfigurationSection map(
      ConfigurationSection source);

  //  @Mapping(target = "audit", source = "audit", qualifiedBy = AuditMapperQualifier.class)
  @Mapping(target = "audit", ignore = true)
  @Mapping(
      target = "organization",
      source = "organization",
      qualifiedBy = {OrganizationMapperQualifier.class, Shallow.class})
  public abstract nl.saxion.e6.recondition.api.v1.model.ConfigSectionDefinition map(
      ConfigSectionDefinition source);

  @Inject protected RuleMapper ruleMapper;

  protected List<nl.saxion.e6.recondition.api.v1.model.Rule> mapRules(
      List<ConfigSectionRule> rules) {
    if (rules == null) {
      return null;
    }
    return rules.stream()
        .sorted(Comparator.comparing(ConfigSectionRule::getSortOrder))
        .map(
            link -> {
              nl.saxion.e6.recondition.api.v1.model.Rule apiRule =
                  ruleMapper.mapShallow(link.getRule());
              apiRule.setSortOrder(link.getSortOrder());
              return apiRule;
            })
        .collect(Collectors.toList());
  }
}
