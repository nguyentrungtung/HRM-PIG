package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Who to call in an emergency (BR-07, optional).
 *
 * @param name full name
 * @param relation relation to the employee
 * @param phone 10 digits starting with 0
 */
public record EmergencyContactDto(
    @Size(max = 150) String name,
    @Size(max = 50) String relation,
    @Pattern(regexp = "(0\\d{9})?") String phone) {}
