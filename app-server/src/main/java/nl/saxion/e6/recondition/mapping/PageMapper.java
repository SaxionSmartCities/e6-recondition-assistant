package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.domain.projection.EscalationSummary;
import nl.saxion.e6.recondition.domain.projection.JobSummary;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.mapping.annotations.Deep;
import nl.saxion.e6.recondition.mapping.annotations.EscalationSummaryMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.JobSummaryMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.UserMapperQualifier;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * This mapper defines the mapping from the domain PagedResult to the API PagedResult as defined by
 * OpenAPI. One way only.
 *
 * @author Jaap Reitsma
 */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {UserMapper.class, JavaTimeMapper.class, JobSummaryMapper.class, EscalationSummaryMapper.class})
public interface PageMapper {
  @Mapping(
      target = "data",
      source = "data",
      qualifiedBy = {UserMapperQualifier.class, Deep.class})
  @Mapping(target = "removeDataItem", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.Page mapUserPage(PagedResult<User> source);

  @Mapping(
          target = "data",
          source = "data",
          qualifiedBy = {JobSummaryMapperQualifier.class})
  @Mapping(target = "removeDataItem", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.Page mapJobSummaryPage(PagedResult<JobSummary> source);

  @Mapping(
          target = "data",
          source = "data",
          qualifiedBy = {EscalationSummaryMapperQualifier.class})
  @Mapping(target = "removeDataItem", ignore = true)
  nl.saxion.e6.recondition.api.v1.model.Page mapEscalationSummaryPage(PagedResult<EscalationSummary> source);
}
