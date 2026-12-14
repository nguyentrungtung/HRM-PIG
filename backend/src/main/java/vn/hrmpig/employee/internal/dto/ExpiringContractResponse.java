package vn.hrmpig.employee.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.employee.ContractType;

/**
 * A contract ending soon, for the HR list filtered 30/60/90 days (US-07).
 *
 * @param id contract id
 * @param employeeId employee
 * @param employeeCode employee code
 * @param employeeName employee full name
 * @param number contract number
 * @param type kind
 * @param endDate last day
 * @param daysRemaining days from today to the end date
 */
public record ExpiringContractResponse(
    UUID id,
    UUID employeeId,
    String employeeCode,
    String employeeName,
    String number,
    ContractType type,
    LocalDate endDate,
    long daysRemaining) {}
