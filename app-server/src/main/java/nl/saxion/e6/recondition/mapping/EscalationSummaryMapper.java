package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.projection.EscalationSummary;
import nl.saxion.e6.recondition.mapping.annotations.EscalationSummaryMapperQualifier;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;

/** This mapper defines the mapping from the domain JobSummary to the API JobSummary as defined by OpenAPI. */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
        uses = {JobSummaryMapper.class, JavaTimeMapper.class})
@EscalationSummaryMapperQualifier
public interface EscalationSummaryMapper {

  @Mapping(target = "assignedOperator", source = "assignedOperatorId")
  @Mapping(target = "startedAt", source = "startTime")
  @Mapping(target = "lastUpdated", source = "closeTime")
  @Mapping(target = "status", source = "jobStatus")
  @Mapping(target = "deviceTypeName", ignore = true)
  @Mapping(target = "unuCategory", source = "deviceFamily")
  @Mapping(target = "unuCategoryName", ignore = true)
  @Mapping(target = "currentSection", ignore = true)
  @Mapping(target = "thumbnailUrl", ignore = true)
  @Mapping(target = "elapsedMinutes", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.EscalationQueueItem map(EscalationSummary source);

  nl.saxion.e6.recondition.api.v1.model.EscalationQueueItem[] map(List<EscalationSummary> source);
}
