package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.workflow.StepRulePrompt;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/** This mapper defines the mapping from the domain StepRulePrompt to the API StepRulePrompt as defined by OpenAPI. */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN)

public interface StepRulePromptMapper {

  @Mapping(target = "removeMetadataItem", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.StepRulePrompt map(StepRulePrompt source);

}
