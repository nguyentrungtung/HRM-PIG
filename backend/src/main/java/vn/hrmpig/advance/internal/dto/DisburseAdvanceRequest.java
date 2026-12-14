package vn.hrmpig.advance.internal.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import vn.hrmpig.advance.internal.entity.PaymentMethod;

/** Record disbursement of an approved advance (US-54 AC2). */
public record DisburseAdvanceRequest(
    @NotNull @Min(1) Long amount,
    @NotNull LocalDate disbursedDate,
    @NotNull PaymentMethod method,
    @Size(max = 500) String note,
    Long version) {}
