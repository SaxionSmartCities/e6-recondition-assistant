package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import nl.saxion.e6.recondition.domain.UnacceptableOutcomeType;

@Converter
public class UnacceptableResponseSetConverter
    implements AttributeConverter<Set<UnacceptableOutcomeType>, String> {
  @Override
  public String convertToDatabaseColumn(Set<UnacceptableOutcomeType> value) {
    return value == null ? null : value.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
  }

  @Override
  public Set<UnacceptableOutcomeType> convertToEntityAttribute(String value) {
    if (value == null) {
      return null;
    }
    return value.isEmpty() ? Set.of() : Arrays.stream(value.split(",", -1))
        .map(UnacceptableOutcomeType::valueOf).collect(Collectors.toUnmodifiableSet());
  }
}