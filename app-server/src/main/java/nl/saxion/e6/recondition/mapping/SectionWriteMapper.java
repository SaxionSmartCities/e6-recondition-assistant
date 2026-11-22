package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.api.v1.model.CreateSectionRequest;
import nl.saxion.e6.recondition.api.v1.model.SectionWriteResponse;
import nl.saxion.e6.recondition.api.v1.model.UpdateSectionRequest;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface SectionWriteMapper {
    @Mapping(target = "recordVersion", ignore = true)
    SectionWriteRequest map(CreateSectionRequest source);

    SectionWriteRequest map(UpdateSectionRequest source);

    SectionWriteResponse map(SectionWriteResult source);
}