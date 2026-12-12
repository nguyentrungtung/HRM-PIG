package vn.hrmpig.attendance.internal.service.punch;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.punch.TimekeeperFileParser.ParsedRow;
import vn.hrmpig.shared.BusinessException;

/** Column-resolution, timestamp-parsing, and CSV line-splitting helpers for timekeeper imports. */
final class TimekeeperRowParser {

  record ColumnIndexes(int codeCol, int dtCol, int dateCol, int timeCol) {}

  private TimekeeperRowParser() {}

  static ColumnIndexes resolveColumns(
      Map<String, Integer> headers, AttendanceImportMapping mapping) {
    int codeCol = requireCol(headers, mapping.getAttendanceCodeColumn());
    if ("SINGLE".equals(mapping.getTimeMode())) {
      int dtCol = requireCol(headers, mapping.getDatetimeColumn());
      return new ColumnIndexes(codeCol, dtCol, -1, -1);
    }
    int dateCol = requireCol(headers, mapping.getDateColumn());
    int timeCol = requireCol(headers, mapping.getTimeColumn());
    return new ColumnIndexes(codeCol, -1, dateCol, timeCol);
  }

  private static int requireCol(Map<String, Integer> headers, String colName) {
    if (colName == null || colName.isBlank()) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_IMPORT_MAPPING, "Mapped column name is blank");
    }
    Integer idx = headers.get(colName.strip().toLowerCase(Locale.ROOT));
    if (idx == null) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_IMPORT_MAPPING, "Column not found in file: " + colName);
    }
    return idx;
  }

  static ParsedRow parseSingle(int rowNum, String code, String rawDt, String pattern) {
    if (code.isEmpty()) {
      return new ParsedRow(rowNum, code, rawDt, null, "Missing attendance code");
    }
    try {
      DateTimeFormatter fmt =
          DateTimeFormatter.ofPattern(
              pattern == null || pattern.isBlank() ? "yyyy-MM-dd HH:mm:ss" : pattern);
      return new ParsedRow(rowNum, code, rawDt, LocalDateTime.parse(rawDt, fmt), null);
    } catch (DateTimeParseException | IllegalArgumentException ex) {
      return new ParsedRow(rowNum, code, rawDt, null, "Invalid timestamp format");
    }
  }

  static ParsedRow parseSplit(
      int rowNum, String code, String rawDate, String rawTime, AttendanceImportMapping mapping) {
    String combined = (rawDate + " " + rawTime).strip();
    if (code.isEmpty()) {
      return new ParsedRow(rowNum, code, combined, null, "Missing attendance code");
    }
    try {
      String df =
          mapping.getDateFormat() == null || mapping.getDateFormat().isBlank()
              ? "dd/MM/yyyy"
              : mapping.getDateFormat();
      String tf =
          mapping.getTimeFormat() == null || mapping.getTimeFormat().isBlank()
              ? "HH:mm"
              : mapping.getTimeFormat();
      LocalDate date = LocalDate.parse(rawDate, DateTimeFormatter.ofPattern(df));
      LocalTime time = LocalTime.parse(rawTime, DateTimeFormatter.ofPattern(tf));
      return new ParsedRow(rowNum, code, combined, LocalDateTime.of(date, time), null);
    } catch (DateTimeParseException | IllegalArgumentException ex) {
      return new ParsedRow(rowNum, code, combined, null, "Invalid date or time format");
    }
  }

  static List<String> splitCsv(String line, char sep) {
    List<String> out = new ArrayList<>();
    StringBuilder cur = new StringBuilder();
    boolean inQuotes = false;
    for (int i = 0; i < line.length(); i++) {
      char ch = line.charAt(i);
      if (ch == '"') {
        if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
          cur.append('"');
          i++;
        } else {
          inQuotes = !inQuotes;
        }
      } else if (ch == sep && !inQuotes) {
        out.add(cur.toString());
        cur.setLength(0);
      } else {
        cur.append(ch);
      }
    }
    out.add(cur.toString());
    return out;
  }
}
