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

  private static final int MAX_PHYSICAL_LINES = 200_000;

  private TimekeeperCsvParser() {}

  static List<ParsedRow> parse(InputStream input, AttendanceImportMapping mapping) {
    try (BufferedReader reader =
        new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
      int headerIdx = mapping.getHeaderRow() - 1;
      String headerLine = readHeaderLine(reader, headerIdx);
      char sep = headerLine.contains(";") && !headerLine.contains(",") ? ';' : ',';
      ColumnIndexes cols =
          TimekeeperRowParser.resolveColumns(
              readHeaders(TimekeeperRowParser.splitCsv(headerLine, sep)), mapping);
      return readDataRows(reader, headerIdx + 1, sep, cols, mapping);
    } catch (IOException ex) {
      throw new BusinessException(
          TimekeeperFileParser.UNPROCESSABLE_IMPORT_FILE, "Could not read .csv file");
    }
  }

  private static String readHeaderLine(BufferedReader reader, int headerIdx) throws IOException {
    if (headerIdx < 0) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_IMPORT_MAPPING, "Header row not found in CSV");
    }
    String line = null;
    for (int i = 0; i <= headerIdx; i++) {
      line = reader.readLine();
      if (line == null) {
        throw new BusinessException(
            AttendanceErrorCode.INVALID_IMPORT_MAPPING, "Header row not found in CSV");
      }
    }
    return stripBom(line);
  }

  private static List<ParsedRow> readDataRows(
      BufferedReader reader,
      int headerRowNum,
      char sep,
      ColumnIndexes cols,
      AttendanceImportMapping mapping)
      throws IOException {
    List<ParsedRow> rows = new ArrayList<>();
    int lineNum = headerRowNum;
    int physicalLines = 0;
    String rawLine;
    while ((rawLine = reader.readLine()) != null) {
      lineNum++;
      physicalLines++;
      if (physicalLines > MAX_PHYSICAL_LINES) {
        throw new BusinessException(
            TimekeeperFileParser.UNPROCESSABLE_IMPORT_FILE,
            "File exceeds maximum " + TimekeeperFileParser.MAX_ROWS + " data rows");
      }
      ParsedRow parsed = parseLine(lineNum, rawLine, sep, cols, mapping);
      if (parsed != null) {
        if (rows.size() >= TimekeeperFileParser.MAX_ROWS) {
          throw new BusinessException(
              TimekeeperFileParser.UNPROCESSABLE_IMPORT_FILE,
              "File exceeds maximum " + TimekeeperFileParser.MAX_ROWS + " data rows");
        }
        rows.add(parsed);
      }
    }
    return rows;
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
