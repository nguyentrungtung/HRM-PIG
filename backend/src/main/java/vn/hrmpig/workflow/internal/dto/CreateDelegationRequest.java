package vn.hrmpig.workflow.internal.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

/** Request payload to create an approval delegation (US-15). */
public record CreateDelegationRequest(
    @NotNull UUID delegateEmployeeId, @NotNull LocalDate fromDate, @NotNull LocalDate toDate) {}
