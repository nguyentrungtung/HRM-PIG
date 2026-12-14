package vn.hrmpig.employee.internal.service.custom;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.internal.entity.CustomField;
import vn.hrmpig.employee.internal.repository.CustomFieldRepository;
import vn.hrmpig.employee.internal.service.EmployeeErrorCode;
import vn.hrmpig.shared.BusinessException;

/**
 * Checks the custom field values of a record against its company's active fields (US-03 AC2,
 * FR-04). Errors are reported per field as {@code customValues.<fieldId>}.
 */
@Component
public class CustomValues {

  /** Longest TEXT value. */
  static final int MAX_TEXT = 500;

  private final CustomFieldRepository fields;

  CustomValues(CustomFieldRepository fields) {
    this.fields = fields;
  }

  /**
   * The values to store.
   *
   * @param companyId company of the record
   * @param incoming values sent, by field id; {@code null} = unchanged (nothing is checked)
   * @param stored values stored so far
   * @param enforceRequired false for Excel imports, which carry no custom fields (Q4)
   * @return stored values of hidden fields plus the checked values of active ones
   * @throws BusinessException EMPLOYEE_CUSTOM_VALUE with {@code errors} [{field, message}]
   */
  public Map<String, String> check(
      UUID companyId,
      Map<UUID, String> incoming,
      Map<String, String> stored,
      boolean enforceRequired) {
    if (incoming == null) {
      return stored;
    }
    List<CustomField> active =
        fields.findByCompanyIdAndActiveTrueOrderByPositionAscNameAsc(companyId);
    Map<String, String> result = new LinkedHashMap<>(stored);
    active.forEach(f -> result.remove(f.getId().toString()));
    List<Map<String, String>> errors = new ArrayList<>();
    incoming.keySet().stream()
        .filter(id -> active.stream().noneMatch(f -> f.getId().equals(id)))
        .forEach(id -> errors.add(error(id, "Không có trường này ở công ty của hồ sơ")));
    for (CustomField field : active) {
      String value = normalised(incoming.get(field.getId()));
      if (value == null) {
        if (field.isRequired() && enforceRequired) {
          errors.add(error(field.getId(), "Bắt buộc"));
        }
        continue;
      }
      String problem = problem(field, value);
      if (problem == null) {
        result.put(field.getId().toString(), value);
      } else {
        errors.add(error(field.getId(), problem));
      }
    }
    if (!errors.isEmpty()) {
      throw new BusinessException(
          EmployeeErrorCode.CUSTOM_VALUE,
          "Some custom field values are invalid",
          Map.of("errors", List.copyOf(errors)));
    }
    return result;
  }

  private static String normalised(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  /** Why {@code value} does not fit {@code field}, or null. */
  private static String problem(CustomField field, String value) {
    return switch (field.getType()) {
      case TEXT -> value.length() > MAX_TEXT ? "Tối đa " + MAX_TEXT + " ký tự" : null;
      case NUMBER -> isNumber(value) ? null : "Phải là số";
      case DATE -> isDate(value) ? null : "Phải là ngày (yyyy-MM-dd)";
      case SELECT -> field.getOptions().contains(value) ? null : "Không thuộc danh sách chọn";
    };
  }

  private static boolean isNumber(String value) {
    try {
      new BigDecimal(value);
      return true;
    } catch (NumberFormatException e) {
      return false;
    }
  }

  private static boolean isDate(String value) {
    try {
      LocalDate.parse(value);
      return true;
    } catch (DateTimeParseException e) {
      return false;
    }
  }

  private static Map<String, String> error(UUID fieldId, String message) {
    return Map.of("field", "customValues." + fieldId, "message", message);
  }
}
