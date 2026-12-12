package vn.hrmpig.attendance.internal.service.punch;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.punch.TimekeeperFileParser.ParsedRow;
import vn.hrmpig.attendance.internal.service.punch.TimekeeperRowParser.ColumnIndexes;
import vn.hrmpig.shared.BusinessException;

/** Parses UTF-8 .csv timekeeper exports according to an {@link AttendanceImportMapping}. */
final class TimekeeperCsvParser {

  private TimekeeperCsvParser() {}

  static List<ParsedRow> parse(InputStream input, AttendanceImportMapping mapping) {
    try (BufferedReader reader =
        new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
      List<String> lines = reader.lines().toList();
      int headerIdx = mapping.getHeaderRow() - 1;
      if (headerIdx >= lines.size()) {
        throw new BusinessException(
            AttendanceErrorCode.INVALID_IMPORT_MAPPING, "Header row not found in CSV");
      }
      String headerLine = stripBom(lines.get(headerIdx));
      char sep = headerLine.contains(";") && !headerLine.contains(",") ? ';' : ',';
      ColumnIndexes cols =
          TimekeeperRowParser.resolveColumns(
              readHeaders(TimekeeperRowParser.splitCsv(headerLine, sep)), mapping);
      List<ParsedRow> rows = new ArrayList<>();
      for (int i = headerIdx + 1; i < lines.size(); i++) {
        ParsedRow parsed = parseLine(i + 1, lines.get(i), sep, cols, mapping);
        if (parsed != null) {
          rows.add(parsed);
        }
      }
      return rows;
    } catch (IOException ex) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_IMPORT_FILE, "Could not read .csv file");
    }
  }

  private static ParsedRow parseLine(
      int rowNum, String rawLine, char sep, ColumnIndexes cols, AttendanceImportMapping mapping) {
    if (rawLine.isBlank()) {
      return null;
    }
    List<String> vals = TimekeeperRowParser.splitCsv(rawLine, sep);
    String code = colVal(vals, cols.codeCol());
    if ("SINGLE".equals(mapping.getTimeMode())) {
      String rawDt = colVal(vals, cols.dtCol());
      if (code.isEmpty() && rawDt.isEmpty()) {
        return null;
      }
      return TimekeeperRowParser.parseSingle(rowNum, code, rawDt, mapping.getDatetimeFormat());
    }
    String d = colVal(vals, cols.dateCol());
    String t = colVal(vals, cols.timeCol());
    if (code.isEmpty() && d.isEmpty() && t.isEmpty()) {
      return null;
    }
    return TimekeeperRowParser.parseSplit(rowNum, code, d, t, mapping);
  }

  private static Map<String, Integer> readHeaders(List<String> cols) {
    Map<String, Integer> map = new HashMap<>();
    for (int c = 0; c < cols.size(); c++) {
      String name = cols.get(c).strip().toLowerCase(Locale.ROOT);
      if (!name.isEmpty()) {
        map.putIfAbsent(name, c);
      }
    }
    return map;
  }

  private static String colVal(List<String> vals, int idx) {
    return idx >= 0 && idx < vals.size() ? vals.get(idx).strip() : "";
  }

  private static String stripBom(String s) {
    return s.startsWith("\uFEFF") ? s.substring(1) : s;
  }
}
