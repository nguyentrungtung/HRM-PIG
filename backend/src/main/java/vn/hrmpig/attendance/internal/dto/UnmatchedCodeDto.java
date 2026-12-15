package vn.hrmpig.attendance.internal.dto;

/**
 * A timekeeper code in an import that no employee carries yet (TASK-036 AC10, AC28).
 *
 * @param attendanceCode the code in the file
 * @param employeeName the name the file prints next to it, or empty
 * @param punches how many punches were skipped for it
 */
public record UnmatchedCodeDto(String attendanceCode, String employeeName, int punches) {}
