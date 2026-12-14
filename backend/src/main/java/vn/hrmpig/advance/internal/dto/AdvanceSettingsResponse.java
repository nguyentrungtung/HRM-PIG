package vn.hrmpig.advance.internal.dto;

import java.util.UUID;

/** Company settlement deadline settings. */
public record AdvanceSettingsResponse(UUID companyId, int settlementDays, long version) {}
