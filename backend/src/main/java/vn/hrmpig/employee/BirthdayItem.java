package vn.hrmpig.employee;

import java.util.UUID;

/**
 * Active employee birthday projection without birth year or full date of birth (BR-36 privacy).
 *
 * @param employeeId employee id
 * @param fullName full name
 * @param month birth month (1..12)
 * @param day birth day of month (1..31)
 */
public record BirthdayItem(UUID employeeId, String fullName, int month, int day) {}
