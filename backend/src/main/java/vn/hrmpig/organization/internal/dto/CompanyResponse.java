package vn.hrmpig.organization.internal.dto;

import java.util.List;
import java.util.UUID;

/**
 * A company as the API shows it.
 *
 * @param id company id
 * @param code company code
 * @param name display name
 * @param employeeCodePrefix prefix of employee codes
 * @param weeklyDaysOff ISO days of week
 * @param approvalReminderHours reminder delay in hours
 * @param version optimistic-lock version
 */
public record CompanyResponse(
    UUID id,
    String code,
    String name,
    String employeeCodePrefix,
    List<Integer> weeklyDaysOff,
    int approvalReminderHours,
    long version) {}
