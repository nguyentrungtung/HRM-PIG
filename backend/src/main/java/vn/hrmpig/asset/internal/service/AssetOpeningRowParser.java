package vn.hrmpig.asset.internal.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import vn.hrmpig.asset.internal.entity.Asset;
import vn.hrmpig.asset.internal.entity.AssetStatus;
import vn.hrmpig.asset.internal.entity.AssetType;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.excel.ExcelImports;
import vn.hrmpig.shared.excel.ExcelRow;
import vn.hrmpig.shared.excel.RowError;

/** Pure row parser & validator for opening asset Excel imports (US-53, BR-44). */
final class AssetOpeningRowParser {

  static final String CODE = "Mã tài sản";
  static final String NAME = "Tên tài sản";
  static final String TYPE = "Mã loại tài sản";
  static final String EMPLOYEE_CODE = "Mã nhân viên";
  static final String ASSIGNED_DATE = "Ngày cấp";
  static final String VALUE = "Giá trị";
  static final String SERIAL = "Serial";
  static final String SUPPLIER = "Nhà cung cấp";
  static final String NOTE = "Ghi chú";

  static final List<String[]> COLUMNS =
      List.of(
          new String[] {CODE, "Có", "Mã tài sản duy nhất trong công ty (tối đa 40 ký tự)"},
          new String[] {NAME, "Có", "Tên tài sản (tối đa 200 ký tự)"},
          new String[] {TYPE, "Có", "Mã tiền tố hoặc tên loại tài sản đang hoạt động (vd LT)"},
          new String[] {
            EMPLOYEE_CODE, "Không", "Mã nhân viên đang giữ tài sản (để trống nếu ở trong kho)"
          },
          new String[] {
            ASSIGNED_DATE, "Khi có NV", "Ngày cấp dạng dd/mm/yyyy (bắt buộc nếu có NV)"
          },
          new String[] {VALUE, "Không", "Giá trị tài sản VND nguyên >= 0"},
          new String[] {SERIAL, "Không", "Số serial (tối đa 100 ký tự)"},
          new String[] {SUPPLIER, "Không", "Nhà cung cấp (tối đa 200 ký tự)"},
          new String[] {NOTE, "Không", "Ghi chú (tối đa 500 ký tự)"});

  private static final long MAX_VALUE = 999_999_999_999L;

  private AssetOpeningRowParser() {}

  static List<ParsedRow> parseAll(
      List<ExcelRow> rows,
      Map<String, AssetType> typesByKey,
      Map<String, EmployeeSummary> empsByCode,
      List<RowError> errors) {
    List<ParsedRow> parsed = new ArrayList<>();
    Map<String, Integer> seenCodes = new HashMap<>();
    for (ExcelRow row : rows) {
      ParsedRow item = parseRow(row, typesByKey, empsByCode, errors);
      if (item == null) {
        continue;
      }
      String upper = item.code().toUpperCase(Locale.ROOT);
      Integer first = seenCodes.putIfAbsent(upper, row.number());
      if (first != null) {
        errors.add(new RowError(row.number(), CODE, "Trùng mã tài sản với dòng " + first));
      } else {
        parsed.add(item);
      }
    }
    return parsed;
  }

  private static ParsedRow parseRow(
      ExcelRow row,
      Map<String, AssetType> typesByKey,
      Map<String, EmployeeSummary> empsByCode,
      List<RowError> errors) {
    final int before = errors.size();
    String code = text(row, CODE, 40, true, errors);
    String name = text(row, NAME, 200, true, errors);
    AssetType type = resolveType(row, typesByKey, errors);
    EmployeeSummary holder = resolveHolder(row, empsByCode, errors);
    LocalDate assignedDate = resolveAssignedDate(row, holder != null, errors);
    Long value = parseOptionalValue(row, errors);
    String serial = text(row, SERIAL, 100, false, errors);
    String supplier = text(row, SUPPLIER, 200, false, errors);
    String note = text(row, NOTE, 500, false, errors);
    if (errors.size() > before) {
      return null;
    }
    return new ParsedRow(
        row.number(),
        code,
        name,
        type.getId(),
        holder,
        assignedDate,
        value,
        serial,
        supplier,
        note);
  }

  static void validateExisting(
      UUID companyId,
      CallerAccess caller,
      List<ParsedRow> parsed,
      Map<String, Asset> existingByUpper,
      Function<UUID, Optional<EmployeeSummary>> holderLookup,
      List<RowError> errors) {
    for (ParsedRow item : parsed) {
      Asset existing = existingByUpper.get(item.code().toUpperCase(Locale.ROOT));
      if (existing == null) {
        continue;
      }
      if (existing.getStatus() != AssetStatus.IN_STOCK
          && existing.getStatus() != AssetStatus.IN_USE) {
        errors.add(
            new RowError(
                item.rowNumber(),
                CODE,
                "Tài sản mã "
                    + existing.getCode()
                    + " đang ở trạng thái "
                    + existing.getStatus()
                    + ", không thể cập nhật bằng nhập đầu kỳ"));
        continue;
      }
      if (!canReachExisting(companyId, caller, existing, holderLookup)) {
        errors.add(
            new RowError(
                item.rowNumber(),
                CODE,
                "Tài sản mã " + existing.getCode() + " đang thuộc phạm vi ngoài quyền của bạn"));
      }
    }
  }

  private static boolean canReachExisting(
      UUID companyId,
      CallerAccess caller,
      Asset existing,
      Function<UUID, Optional<EmployeeSummary>> holderLookup) {
    if (existing.getHolderEmployeeId() != null) {
      return holderLookup
          .apply(existing.getHolderEmployeeId())
          .filter(h -> companyId.equals(h.companyId()))
          .map(h -> caller.reaches(companyId, h.unitId(), h.accountId()))
          .orElse(false);
    }
    if (existing.getLocationUnitId() != null) {
      return caller.reaches(companyId, existing.getLocationUnitId(), null);
    }
    return true;
  }

  private static AssetType resolveType(
      ExcelRow row, Map<String, AssetType> typesByKey, List<RowError> errors) {
    String raw = row.get(TYPE);
    AssetType type = raw == null ? null : typesByKey.get(key(raw));
    if (type == null) {
      errors.add(
          new RowError(
              row.number(),
              TYPE,
              raw == null ? "Bắt buộc" : "Không có loại tài sản đang hoạt động: " + raw));
    }
    return type;
  }

  private static EmployeeSummary resolveHolder(
      ExcelRow row, Map<String, EmployeeSummary> empsByCode, List<RowError> errors) {
    String empCode = row.get(EMPLOYEE_CODE);
    if (empCode == null || empCode.isBlank()) {
      return null;
    }
    EmployeeSummary emp = empsByCode.get(key(empCode));
    if (emp == null) {
      errors.add(
          new RowError(
              row.number(),
              EMPLOYEE_CODE,
              "Không có nhân viên đang làm việc mã " + empCode + " trong phạm vi của bạn"));
    }
    return emp;
  }

  private static LocalDate resolveAssignedDate(
      ExcelRow row, boolean hasHolder, List<RowError> errors) {
    String raw = row.get(ASSIGNED_DATE);
    if (raw == null || raw.isBlank()) {
      if (hasHolder) {
        errors.add(new RowError(row.number(), ASSIGNED_DATE, "Bắt buộc khi có mã nhân viên"));
      }
      return null;
    }
    LocalDate date = ExcelImports.date(raw);
    if (date == null) {
      errors.add(
          new RowError(row.number(), ASSIGNED_DATE, "Ngày không hợp lệ (cần dạng dd/mm/yyyy)"));
    }
    return date;
  }

  private static Long parseOptionalValue(ExcelRow row, List<RowError> errors) {
    String raw = row.get(VALUE);
    if (raw == null || raw.isBlank()) {
      return null;
    }
    Long v = ExcelImports.wholeLong(raw, MAX_VALUE);
    if (v == null) {
      errors.add(new RowError(row.number(), VALUE, "Cần số nguyên VND >= 0"));
    }
    return v;
  }

  private static String text(
      ExcelRow row, String column, int maxLen, boolean required, List<RowError> errors) {
    String raw = row.get(column);
    if (raw == null || raw.isBlank()) {
      if (required) {
        errors.add(new RowError(row.number(), column, "Bắt buộc"));
      }
      return null;
    }
    String clean = raw.strip();
    if (clean.length() > maxLen) {
      errors.add(new RowError(row.number(), column, "Tối đa " + maxLen + " ký tự"));
    }
    return clean;
  }

  static String key(String text) {
    return text.strip().toLowerCase(Locale.ROOT);
  }

  record ParsedRow(
      int rowNumber,
      String code,
      String name,
      UUID typeId,
      EmployeeSummary holder,
      LocalDate assignedDate,
      Long value,
      String serial,
      String supplier,
      String note) {}
}
