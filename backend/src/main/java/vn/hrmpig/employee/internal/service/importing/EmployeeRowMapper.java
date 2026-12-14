package vn.hrmpig.employee.internal.service.importing;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import vn.hrmpig.employee.Gender;
import vn.hrmpig.employee.internal.dto.EmergencyContactDto;
import vn.hrmpig.employee.internal.dto.EmployeeRequest;

/**
 * Turns one import row into the same {@link EmployeeRequest} the form sends, so a row is checked by
 * the same rules (BR-07); every invalid cell is reported with its column (BR-08).
 */
public final class EmployeeRowMapper {

  private static final Validator VALIDATOR =
      Validation.buildDefaultValidatorFactory().getValidator();
  private static final List<DateTimeFormatter> DATE_FORMATS =
      List.of(
          DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT),
          DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT));
  private static final Map<String, Gender> GENDERS =
      Map.of(
          "nam", Gender.MALE,
          "male", Gender.MALE,
          "nữ", Gender.FEMALE,
          "nu", Gender.FEMALE,
          "female", Gender.FEMALE,
          "khác", Gender.OTHER,
          "khac", Gender.OTHER,
          "other", Gender.OTHER);
  private static final Map<String, ImportColumn> PROPERTY_COLUMNS =
      Map.ofEntries(
          Map.entry("fullName", ImportColumn.FULL_NAME),
          Map.entry("dateOfBirth", ImportColumn.DATE_OF_BIRTH),
          Map.entry("bornBeforeHire", ImportColumn.DATE_OF_BIRTH),
          Map.entry("gender", ImportColumn.GENDER),
          Map.entry("nationalId", ImportColumn.NATIONAL_ID),
          Map.entry("phone", ImportColumn.PHONE),
          Map.entry("email", ImportColumn.EMAIL),
          Map.entry("hireDate", ImportColumn.HIRE_DATE),
          Map.entry("unitId", ImportColumn.UNIT_CODE),
          Map.entry("jobTitle", ImportColumn.JOB_TITLE),
          Map.entry("attendanceCode", ImportColumn.ATTENDANCE_CODE),
          Map.entry("address", ImportColumn.ADDRESS),
          Map.entry("taxCode", ImportColumn.TAX_CODE),
          Map.entry("socialInsuranceNo", ImportColumn.SOCIAL_INSURANCE_NO),
          Map.entry("bankAccount", ImportColumn.BANK_ACCOUNT),
          Map.entry("bankName", ImportColumn.BANK_NAME),
          Map.entry("emergencyContact.name", ImportColumn.EMERGENCY_NAME),
          Map.entry("emergencyContact.relation", ImportColumn.EMERGENCY_RELATION),
          Map.entry("emergencyContact.phone", ImportColumn.EMERGENCY_PHONE));

  private final UUID companyId;
  private final Map<String, UUID> unitsByCode;
  private final Map<String, UUID> managersByCode;

  /**
   * A mapper for one company.
   *
   * @param companyId company chosen for the import
   * @param unitsByCode the company's units by lower-case code
   * @param managersByCode working employees of the company by lower-case employee code
   */
  public EmployeeRowMapper(
      UUID companyId, Map<String, UUID> unitsByCode, Map<String, UUID> managersByCode) {
    this.companyId = companyId;
    this.unitsByCode = Map.copyOf(unitsByCode);
    this.managersByCode = Map.copyOf(managersByCode);
  }

  /**
   * The request of a row, or its errors.
   *
   * @param request the request when the row is valid, otherwise null
   * @param errors invalid cells, at most one per column
   */
  public record Result(EmployeeRequest request, List<ImportCellError> errors) {

    /** Copies the errors. */
    public Result {
      errors = List.copyOf(errors);
    }
  }

  /** Maps and checks {@code row}. */
  public Result map(ImportRow row) {
    Map<ImportColumn, String> errors = new EnumMap<>(ImportColumn.class);
    for (ImportColumn column : ImportColumn.values()) {
      if (column.required() && row.get(column) == null) {
        errors.put(column, "Bắt buộc nhập");
      }
    }
    LocalDate born = date(row, ImportColumn.DATE_OF_BIRTH, errors);
    LocalDate hired = date(row, ImportColumn.HIRE_DATE, errors);
    Gender gender = gender(row, errors);
    UUID unitId = lookup(row, ImportColumn.UNIT_CODE, unitsByCode, errors, "Không có đơn vị mã ");
    UUID managerId =
        lookup(
            row,
            ImportColumn.MANAGER_CODE,
            managersByCode,
            errors,
            "Không có nhân viên đang làm việc mã ");
    EmployeeRequest request =
        new EmployeeRequest(
            companyId,
            unitId,
            row.get(ImportColumn.FULL_NAME),
            born,
            gender,
            row.get(ImportColumn.NATIONAL_ID),
            row.get(ImportColumn.PHONE),
            row.get(ImportColumn.EMAIL),
            hired,
            row.get(ImportColumn.JOB_TITLE),
            row.get(ImportColumn.ATTENDANCE_CODE),
            managerId,
            row.get(ImportColumn.ADDRESS),
            row.get(ImportColumn.TAX_CODE),
            row.get(ImportColumn.SOCIAL_INSURANCE_NO),
            row.get(ImportColumn.BANK_ACCOUNT),
            row.get(ImportColumn.BANK_NAME),
            emergency(row),
            List.of(),
            List.of(),
            null,
            null);
    for (ConstraintViolation<EmployeeRequest> v : VALIDATOR.validate(request)) {
      ImportColumn column = PROPERTY_COLUMNS.get(v.getPropertyPath().toString());
      if (column != null) {
        errors.putIfAbsent(column, "Không hợp lệ: " + v.getMessage());
      }
    }
    List<ImportCellError> list = new ArrayList<>();
    errors.forEach((c, m) -> list.add(new ImportCellError(row.rowNumber(), c.title(), m)));
    return new Result(list.isEmpty() ? request : null, list);
  }

  private static LocalDate date(ImportRow row, ImportColumn column, Map<ImportColumn, String> e) {
    String text = row.get(column);
    if (text == null) {
      return null;
    }
    for (DateTimeFormatter format : DATE_FORMATS) {
      try {
        return LocalDate.parse(text, format);
      } catch (DateTimeParseException ignored) {
        // try the next format
      }
    }
    e.put(column, "Ngày không hợp lệ, nhập dạng dd/mm/yyyy");
    return null;
  }

  private static Gender gender(ImportRow row, Map<ImportColumn, String> errors) {
    String text = row.get(ImportColumn.GENDER);
    if (text == null) {
      return null;
    }
    Gender gender = GENDERS.get(text.toLowerCase(Locale.ROOT));
    if (gender == null) {
      errors.put(ImportColumn.GENDER, "Chỉ nhận Nam, Nữ hoặc Khác");
    }
    return gender;
  }

  private static UUID lookup(
      ImportRow row,
      ImportColumn column,
      Map<String, UUID> ids,
      Map<ImportColumn, String> errors,
      String notFound) {
    String code = row.get(column);
    if (code == null) {
      return null;
    }
    UUID id = ids.get(code.toLowerCase(Locale.ROOT));
    if (id == null) {
      errors.put(column, notFound + code);
    }
    return id;
  }

  private static EmergencyContactDto emergency(ImportRow row) {
    String name = row.get(ImportColumn.EMERGENCY_NAME);
    String relation = row.get(ImportColumn.EMERGENCY_RELATION);
    String phone = row.get(ImportColumn.EMERGENCY_PHONE);
    return name == null && relation == null && phone == null
        ? null
        : new EmergencyContactDto(name, relation, phone);
  }
}
