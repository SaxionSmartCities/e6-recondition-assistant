package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.api.v1.model.ConfigurationSetWriteResponse;
import nl.saxion.e6.recondition.api.v1.model.DraftVersionWriteResponse;
import org.mapstruct.Mapper;

@Mapper
public interface ConfigurationSetWriteMapper {
  ConfigurationSetWriteResponse map(ConfigurationSetWriteResult source);

  DraftVersionWriteResponse map(DraftVersionWriteResult source);
}