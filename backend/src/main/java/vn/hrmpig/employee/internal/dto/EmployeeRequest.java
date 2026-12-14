package vn.hrmpig.employee.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import vn.hrmpig.employee.Gender;

/**
 * Body of create and update (US-02, BR-07). The company cannot change on update; {@code version} is
 * required on update.
 *
 * @param companyId company of the record
 * @param unitId unit of that company
 * @param fullName full name
 * @param dateOfBirth before the hire date
 * @param gender gender
 * @param nationalId 12 digits (CCCD), sensitive
 * @param phone 10 digits starting with 0
 * @param email unique in the group, case-insensitive; links the login account
 * @param hireDate first working day
 * @param jobTitle free text
 * @param attendanceCode optional timekeeper code unique per company (US-21)
 * @param managerId direct manager: a working employee of the same company, not the record itself;
 *     {@code null} = the head of the unit (TASK-026 Q1)
 * @param address address
 * @param taxCode 10 to 13 digits, sensitive
 * @param socialInsuranceNo 10 digits, sensitive
 * @param bankAccount up to 30 digits, sensitive
 * @param bankName bank of the account
 * @param emergencyContact who to call in an emergency
 * @param dependents at most 20
 * @param education at most 10
 * @param version version the editor saw (update only)
 * @param customValues values of the company's custom fields by field id (US-03); {@code null}
 *     leaves the stored values unchanged and unchecked
 */
public record EmployeeRequest(
    @NotNull UUID companyId,
    @NotNull UUID unitId,
    @NotBlank @Size(max = 150) String fullName,
    @NotNull LocalDate dateOfBirth,
    @NotNull Gender gender,
    @NotNull @Pattern(regexp = "\\d{12}") String nationalId,
    @NotNull @Pattern(regexp = "0\\d{9}") String phone,
    @NotBlank @Email @Size(max = 254) String email,
    @NotNull LocalDate hireDate,
    @NotBlank @Size(max = 100) String jobTitle,
    @Size(max = 50) String attendanceCode,
    UUID managerId,
    @Size(max = 500) String address,
    @Pattern(regexp = "(\\d{10,13})?") String taxCode,
    @Pattern(regexp = "(\\d{10})?") String socialInsuranceNo,
    @Pattern(regexp = "(\\d{1,30})?") String bankAccount,
    @Size(max = 100) String bankName,
    @Valid EmergencyContactDto emergencyContact,
    @Valid @Size(max = 20) List<DependentDto> dependents,
    @Valid @Size(max = 10) List<EducationDto> education,
    @Min(0) Long version,
    @Size(max = 50) Map<UUID, String> customValues) {

  /** Lists are never null after binding. */
  public EmployeeRequest {
    dependents = dependents == null ? List.of() : List.copyOf(dependents);
    education = education == null ? List.of() : List.copyOf(education);
  }

  /**
   * BR-07: born before the hire date (reported on field {@code bornBeforeHire}).
   *
   * @return true when the dates are missing (other rules report them) or in order
   */
  public @AssertTrue(message = "dateOfBirth must be before hireDate") boolean isBornBeforeHire() {
    return dateOfBirth == null || hireDate == null || dateOfBirth.isBefore(hireDate);
  }
}
