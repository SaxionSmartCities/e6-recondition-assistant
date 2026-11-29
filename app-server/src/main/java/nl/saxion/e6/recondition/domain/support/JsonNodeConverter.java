package nl.saxion.e6.recondition.domain.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.inject.Inject;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;

@Converter
// public class JsonNodeConverter implements AttributeConverter<JsonNode, String> {
public class JsonNodeConverter implements AttributeConverter<Map<String, Object>, String> {

  @Inject private Logger logger;
  @Inject private ObjectMapper objectMapper;

  //  @Override
  //  public String convertToDatabaseColumn(JsonNode attribute) {
  //    if (attribute == null || attribute.isMissingNode() || attribute.isNull()) {
  //      return null;
  //    }
  //    try {
  //      return objectMapper.writeValueAsString(attribute);
  //    } catch (JsonProcessingException e) {
  //      logger.error("Error serializing JsonNode to String", e);
  //      return null;
  //    }
  //  }
  //
  //  @Override
  //  public JsonNode convertToEntityAttribute(String dbData) {
  //    if (dbData == null || dbData.isBlank()) {
  //      // Returning a MissingNode or NullNode prevents NullPointerExceptions in the domain
  //      return JsonNodeFactory.instance.nullNode();
  //    }
  //    try {
  //      return objectMapper.readTree(dbData);
  //    } catch (JsonProcessingException e) {
  //      logger.error("Error parsing JSON string to JsonNode", e);
  //      return JsonNodeFactory.instance.nullNode();
  //    }
  //  }
  @Override
  public String convertToDatabaseColumn(Map<String, Object> attribute) {
    if (attribute == null) {
      return null;
    }
    try {
      return objectMapper.writeValueAsString(attribute);
    } catch (JsonProcessingException e) {
      logger.error("Error serializing metadata to JSON", e);
      return "{}";
    }
  }

  @Override
  public Map<String, Object> convertToEntityAttribute(String dbData) {
    if (dbData == null || dbData.isEmpty()) {
      return new HashMap<>();
    }
    try {
      return objectMapper.readValue(dbData, new TypeReference<Map<String, Object>>() {});
    } catch (IOException e) {
      logger.error("Error deserializing metadata from JSON", e);
      return new HashMap<>();
    }
  }
}
