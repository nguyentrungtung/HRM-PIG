package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.employee.ContractType;

/**
 * Body of adding or changing a labour contract (US-07, BR-06).
 *
 * @param number unique in the company
 * @param type contract kind
 * @param startDate first day
 * @param endDate last day: required and after the start for kinds with a term, absent otherwise
 * @param scanDocumentId optional stored document of the same employee (TASK-038)
 * @param note free text
 * @param version version the editor saw (change only)
 */
@ContractDates
public record ContractRequest(
    @NotBlank @Size(max = 50) String number,
    @NotNull ContractType type,
    @NotNull LocalDate startDate,
    LocalDate endDate,
    UUID scanDocumentId,
    @Size(max = 1000) String note,
    @Min(0) Long version) {}
