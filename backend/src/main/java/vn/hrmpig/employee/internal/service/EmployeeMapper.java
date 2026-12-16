package vn.hrmpig.employee.internal.service;

import java.time.LocalDate;
import vn.hrmpig.employee.internal.dto.DependentDto;
import vn.hrmpig.employee.internal.dto.EducationDto;
import vn.hrmpig.employee.internal.dto.EmergencyContactDto;
import vn.hrmpig.employee.internal.dto.EmployeeListItem;
import vn.hrmpig.employee.internal.dto.EmployeeResponse;
import vn.hrmpig.employee.internal.dto.EmployeeSaved;
import vn.hrmpig.employee.internal.entity.EmergencyContact;
import vn.hrmpig.employee.internal.entity.Employee;

/** Entity to DTO, masking sensitive values when asked (BR-03). */
final class EmployeeMapper {

  private static final int VISIBLE_DIGITS = 4;
  private static final LocalDate PSEUDONYMIZED_DOB_SENTINEL = LocalDate.of(1900, 1, 1);

  private EmployeeMapper() {}

  /**
   * {@code ********1234}: every character but the last four hidden, and always at least half of
   * them (short bank accounts); null stays null.
   */
  static String mask(String value) {
    if (value == null) {
      return null;
    }
    int hidden = Math.max(value.length() - VISIBLE_DIGITS, (value.length() + 1) / 2);
    return "*".repeat(hidden) + value.substring(hidden);
  }

  static EmployeeResponse toResponse(Employee e, boolean masked, String managerName) {
    return new EmployeeResponse(
        e.getId(),
        e.getCode(),
        e.getCompanyId(),
        e.getUnitId(),
        e.getFullName(),
        e.getDateOfBirth() != null
            ? e.getDateOfBirth()
            : (e.isPseudonymized() ? PSEUDONYMIZED_DOB_SENTINEL : null),
        e.getGender(),
        shown(e.getNationalId(), masked),
        e.getPhone(),
        e.getEmail(),
        e.getHireDate(),
        e.getJobTitle(),
        e.getAttendanceCode(),
        e.getManagerId(),
        managerName,
        e.getAddress(),
        shown(e.getTaxCode(), masked),
        shown(e.getSocialInsuranceNo(), masked),
        shown(e.getBankAccount(), masked),
        e.getBankName(),
        contact(e.getEmergencyContact()),
        e.getDependents().stream()
            .map(d ->
                new DependentDto(
                    d.getFullName(),
                    d.getRelation(),
                    d.getDateOfBirth(),
                    shown(d.getTaxCode(), masked)))
            .toList(),
        e.getEducation().stream()
            .map(c ->
                new EducationDto(c.getLevel(), c.getSchool(), c.getMajor(), c.getGraduationYear()))
            .toList(),
        e.getStatus(),
        e.getAccountId(),
        masked,
        e.getVersion(),
        e.getCustomValues(),
        e.getLeavingOn(),
        e.getLeavingReason(),
        e.getPseudonym(),
        e.getPseudonymizedAt());
  }

  static EmployeeListItem toListItem(Employee e) {
    return new EmployeeListItem(
        e.getId(),
        e.getCode(),
        e.getFullName(),
        e.getCompanyId(),
        e.getUnitId(),
        e.getJobTitle(),
        e.getEmail(),
        e.getPhone(),
        e.getHireDate(),
        e.getStatus(),
        e.getLeavingOn(),
        e.getPseudonym(),
        e.getPseudonymizedAt());
  }

  static EmployeeSaved toSaved(Employee e) {
    return new EmployeeSaved(e.getId(), e.getCode(), e.getVersion());
  }

  private static String shown(String value, boolean masked) {
    return masked ? mask(value) : value;
  }

  private static EmergencyContactDto contact(EmergencyContact c) {
    return c == null ? null : new EmergencyContactDto(c.getName(), c.getRelation(), c.getPhone());
  }
}
