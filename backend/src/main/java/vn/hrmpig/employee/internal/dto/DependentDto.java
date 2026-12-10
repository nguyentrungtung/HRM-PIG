package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * A dependent for personal income tax (BR-07). The tax code is sensitive (masked, encrypted).
 *
 * @param fullName full name
 * @param relation relation to the employee
 * @param dateOfBirth date of birth
 * @param taxCode 10 to 13 digits
 */
public record DependentDto(
    @NotBlank @Size(max = 150) String fullName,
    @NotBlank @Size(max = 50) String relation,
    @Past LocalDate dateOfBirth,
    @Pattern(regexp = "(\\d{10,13})?") String taxCode) {}
