package vn.hrmpig.onboarding.internal.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.List;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Converts {@code List<TemplateItemSpec>} to and from the {@code onb_template.items} jsonb column.
 */
@Converter
class TemplateItemsConverter implements AttributeConverter<List<TemplateItemSpec>, String> {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Override
  public String convertToDatabaseColumn(List<TemplateItemSpec> value) {
    return JSON.writeValueAsString(value == null ? List.of() : value);
  }

  @Override
  public List<TemplateItemSpec> convertToEntityAttribute(String column) {
    if (column == null || column.isBlank()) {
      return List.of();
    }
    return List.copyOf(JSON.readValue(column, new TypeReference<List<TemplateItemSpec>>() {}));
  }
}
