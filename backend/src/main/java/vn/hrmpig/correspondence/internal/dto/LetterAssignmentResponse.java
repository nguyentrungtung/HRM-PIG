package vn.hrmpig.correspondence.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.correspondence.internal.entity.AssignmentStatus;

/** One handling assignment turn returned in incoming letter details. */
public record LetterAssignmentResponse(
    UUID id,
    int position,
    UUID assignedByAccountId,
    String assignedByName,
    UUID assigneeEmployeeId,
    UUID assigneeAccountId,
    String assigneeName,
    String instruction,
    LocalDate dueDate,
    AssignmentStatus status,
    boolean overdue,
    String resultNote,
    Instant completedAt,
    Instant remindedAt) {}
