package vn.hrmpig.employee;

import java.time.LocalDate;
import java.util.UUID;

/** Running contract ending within a calendar range, for HR calendar visibility (BR-36). */
public record ExpiringContractItem(
    UUID contractId,
    UUID employeeId,
    String employeeCode,
    String employeeName,
    UUID unitId,
    UUID accountId,
    String number,
    LocalDate endDate) {}
