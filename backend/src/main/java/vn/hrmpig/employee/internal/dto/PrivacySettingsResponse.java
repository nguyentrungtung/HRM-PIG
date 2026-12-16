package vn.hrmpig.employee.internal.dto;

import java.util.UUID;

/** Company privacy retention configuration (US-52, ADR-0015). */
public record PrivacySettingsResponse(UUID companyId, int pseudonymizeAfterYears, long version) {}
