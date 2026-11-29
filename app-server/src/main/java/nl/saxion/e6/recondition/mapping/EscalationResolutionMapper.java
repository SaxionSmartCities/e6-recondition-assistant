package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.mapping.annotations.EscalationResolutionMapperQualifier;
import nl.saxion.e6.recondition.domain.workflow.EscalationResolution;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/** This mapper defines the mapping from the domain EscalationResolution to the API EscalationResolution as defined by OpenAPI. */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN)
@EscalationResolutionMapperQualifier
public interface EscalationResolutionMapper {

  nl.saxion.e6.recondition.api.v1.model.EscalationResolution map(EscalationResolution source);

  EscalationResolution map(nl.saxion.e6.recondition.api.v1.model.EscalationResolution source);
}
