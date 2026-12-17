package vn.hrmpig.correspondence.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/** Request payload to assign an incoming letter to an employee with instruction and due date. */
public record AssignLetterRequest(
    @NotNull UUID assigneeEmployeeId,
    @NotBlank @Size(max = 1000) String instruction,
    @NotNull LocalDate dueDate,
    Long version) {}
