package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.projection.JobSummary;
import nl.saxion.e6.recondition.mapping.annotations.JobSummaryMapperQualifier;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * This mapper defines the mapping from the domain JobSummary to the API JobSummary as defined by OpenAPI.
 */
@Mapper(
        unmappedSourcePolicy = ReportingPolicy.IGNORE,
        unmappedTargetPolicy = ReportingPolicy.WARN,
        uses = {JavaTimeMapper.class})
@JobSummaryMapperQualifier
public interface JobSummaryMapper {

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
    nl.saxion.e6.recondition.api.v1.model.JobQueueItem map(JobSummary source);
}
