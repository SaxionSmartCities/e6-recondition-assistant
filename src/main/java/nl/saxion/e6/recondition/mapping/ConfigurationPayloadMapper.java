package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.ConfigurationPayload;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/** Mapper for ConfigurationPayload between domain and API models. */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {JavaTimeMapper.class})
public interface ConfigurationPayloadMapper {

  nl.saxion.e6.recondition.api.v1.model.ConfigurationPayload map(ConfigurationPayload source);
}
