package vn.hrmpig.organization.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Create or update a company. On create, missing {@code weeklyDaysOff} / {@code
 * approvalReminderHours} take the defaults (Sat + Sun, 24 h — Q5).
 *
 * @param code company code, unique in the group
 * @param name display name
 * @param employeeCodePrefix 1–10 upper-case letters or digits, unique in the group
 * @param weeklyDaysOff ISO days of week (1 = Monday … 7 = Sunday)
 * @param approvalReminderHours 1–168
 * @param version the version the editor saw; required on update, ignored on create (TASK-049)
 */
public record CompanyRequest(
    @NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9_-]+") String code,
    @NotBlank @Size(max = 200) String name,
    @NotBlank @Pattern(regexp = "[A-Z0-9]{1,10}") String employeeCodePrefix,
    @Size(min = 1, max = 7) List<@NotNull @Min(1) @Max(7) Integer> weeklyDaysOff,
    @Min(1) @Max(168) Integer approvalReminderHours,
    @Min(0) Long version) {}
