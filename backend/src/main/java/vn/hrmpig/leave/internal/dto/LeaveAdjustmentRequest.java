package vn.hrmpig.leave.internal.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Manual leave-balance adjustment request (US-18 AC6: mandatory reason).
 *
 * @param year target calendar year
 * @param deltaDays signed adjustment in 0.5-day steps (non-zero)
 * @param reason mandatory explanation
 */
public record LeaveAdjustmentRequest(
    @Min(2000) @Max(2100) int year,
    @NotNull @DecimalMin("-365.0") @DecimalMax("365.0") BigDecimal deltaDays,
    @NotBlank @Size(max = 500) String reason) {}
