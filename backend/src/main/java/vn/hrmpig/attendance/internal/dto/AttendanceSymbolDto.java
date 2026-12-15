package vn.hrmpig.attendance.internal.dto;

/**
 * One line of the symbol legend (TASK-036 AC19, AC22).
 *
 * @param code what the symbol stands for, e.g. {@code WORK} or {@code ANNUAL}
 * @param symbol the symbol the company shows
 * @param defaultSymbol the symbol used without the company's own
 */
public record AttendanceSymbolDto(String code, String symbol, String defaultSymbol) {}
