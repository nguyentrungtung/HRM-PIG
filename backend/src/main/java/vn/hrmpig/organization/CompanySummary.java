package vn.hrmpig.organization;

import java.util.UUID;

/**
 * Summary of a company visible to the caller (TASK-025).
 *
 * @param id company id
 * @param code company code
 * @param name company display name
 * @param status company status ({@code ACTIVE} or {@code INACTIVE})
 */
public record CompanySummary(UUID id, String code, String name, String status) {}
