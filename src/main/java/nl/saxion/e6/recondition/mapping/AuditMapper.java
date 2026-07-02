package nl.saxion.e6.recondition.mapping;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import nl.saxion.e6.recondition.domain.Audit;
import nl.saxion.e6.recondition.mapping.annotations.AuditMapperQualifier;
import nl.saxion.e6.recondition.mapping.annotations.UserMapperQualifier;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/** This mapper defines the mapping from the domain Audit to the API Audit as defined by OpenAPI. */
@Mapper(
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    unmappedTargetPolicy = ReportingPolicy.WARN,
    uses = {UserMapper.class})
@AuditMapperQualifier
public interface AuditMapper {

  @Mapping(target = "createdAt", source = "createdAt")
  @Mapping(target = "modifiedAt", source = "modifiedAt")
  @Mapping(target = "createdBy", source = "createdBy", qualifiedBy = UserMapperQualifier.class)
  @Mapping(target = "modifiedBy", source = "modifiedBy", qualifiedBy = UserMapperQualifier.class)
  nl.saxion.e6.recondition.api.v1.model.Audit map(Audit source);

  default OffsetDateTime mapInstant(Instant instant) {
    return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
  }
}
