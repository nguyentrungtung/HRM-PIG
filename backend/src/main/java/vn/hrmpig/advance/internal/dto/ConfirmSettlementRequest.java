package vn.hrmpig.advance.internal.dto;

import jakarta.validation.constraints.Size;
import vn.hrmpig.advance.internal.entity.PaymentMethod;

/** Confirm settlement (refund received or top-up paid) and lock editing (US-55 AC2, AC3). */
public record ConfirmSettlementRequest(
    PaymentMethod method, @Size(max = 500) String note, Long version) {}
