package vn.hrmpig.employee.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.employee.ContractStatus;
import vn.hrmpig.employee.ContractType;

/**
 * A labour contract with its status on the day of reading (US-07).
 *
 * @param id contract id
 * @param companyId company
 * @param employeeId employee
 * @param number contract number
 * @param type kind
 * @param startDate first day
 * @param endDate last day, or null
 * @param scanDocumentId attached scan, or null
 * @param note free text
 * @param terminatedOn early end, or null
 * @param terminationReason why it ended early, or null
 * @param status derived status
 * @param version for the next change
 */
public record ContractResponse(
    UUID id,
    UUID companyId,
    UUID employeeId,
    String number,
    ContractType type,
    LocalDate startDate,
    LocalDate endDate,
    UUID scanDocumentId,
    String note,
    LocalDate terminatedOn,
    String terminationReason,
    ContractStatus status,
    long version) {}
