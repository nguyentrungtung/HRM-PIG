package vn.hrmpig.organization.internal.entity;

/**
 * Editable fields of a company.
 *
 * @param code company code, unique in the group
 * @param name display name
 * @param employeeCodePrefix prefix of employee codes, unique in the group
 * @param weeklyDaysOff ISO days of week (1 = Monday … 7 = Sunday)
 * @param approvalReminderHours remind approvers after this many hours
 */
public record CompanySettings(
    String code,
    String name,
    String employeeCodePrefix,
    short[] weeklyDaysOff,
    int approvalReminderHours) {}
