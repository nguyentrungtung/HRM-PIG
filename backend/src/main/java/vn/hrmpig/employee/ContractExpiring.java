package vn.hrmpig.employee;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A labour contract entered the 30-day expiry window (BR-06, BR-19); published once per contract
 * end date. In-app notifications (TASK-030) listen to it.
 *
 * @param contractId the contract
 * @param groupId tenant group
 * @param companyId company of the contract
 * @param employeeId employee of the contract
 * @param employeeCode employee code
 * @param employeeName employee full name
 * @param number contract number
 * @param endDate last day of the contract
 * @param daysRemaining days from the scan day to the end date
 */
public record ContractExpiring(
    UUID contractId,
    UUID groupId,
    UUID companyId,
    UUID employeeId,
    String employeeCode,
    String employeeName,
    String number,
    LocalDate endDate,
    long daysRemaining) {}
