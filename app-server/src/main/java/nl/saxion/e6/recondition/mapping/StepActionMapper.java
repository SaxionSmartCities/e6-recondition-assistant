package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.mapping.annotations.StepActionMapperQualifier;
import nl.saxion.e6.recondition.domain.workflow.StepAction;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/** This mapper defines the mapping from the domain StepAction to the API StepAction as defined by OpenAPI. */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {StepRulePromptMapper.class})
@StepActionMapperQualifier
public interface StepActionMapper {

  @Mapping(target = "removeRulesItem", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.StepAction map(StepAction source);

}
