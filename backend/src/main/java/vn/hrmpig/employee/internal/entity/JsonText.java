package vn.hrmpig.employee.internal.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** JSON stored in {@code text} columns of the employee module. */
final class JsonText {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private JsonText() {}

  /** {@code {"fieldId": "value"}} kept in insertion order. */
  @Converter
  static final class StringMap implements AttributeConverter<Map<String, String>, String> {

    @Override
    public String convertToDatabaseColumn(Map<String, String> value) {
      return JSON.writeValueAsString(value == null ? Map.of() : value);
    }

    @Override
    public Map<String, String> convertToEntityAttribute(String column) {
      if (column == null || column.isBlank()) {
        return new LinkedHashMap<>();
      }
      return JSON.readValue(column, new TypeReference<LinkedHashMap<String, String>>() {});
    }
  }

  /** {@code ["a", "b"]}. */
  @Converter
  static final class StringList implements AttributeConverter<List<String>, String> {

    @Override
    public String convertToDatabaseColumn(List<String> value) {
      return JSON.writeValueAsString(value == null ? List.of() : value);
    }

    @Override
    public List<String> convertToEntityAttribute(String column) {
      if (column == null || column.isBlank()) {
        return List.of();
      }
      return List.copyOf(JSON.readValue(column, new TypeReference<List<String>>() {}));
    }
  }
}
