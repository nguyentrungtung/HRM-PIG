package vn.hrmpig.reporting.internal.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.reporting.internal.dto.CompanyHeadcountItemResponse;
import vn.hrmpig.reporting.internal.dto.HeadcountReportResponse;
import vn.hrmpig.reporting.internal.dto.UnitHeadcountItemResponse;
import vn.hrmpig.shared.excel.ExcelExports;

/** Writes a 2-sheet formula-safe consolidated headcount workbook (SEC-14, US-23). */
@Component
public class HeadcountExcelWriter {

  private static final List<String> COMPANY_HEADERS =
      List.of(
          "Mã công ty",
          "Tên công ty",
          "Trạng thái",
          "Đầu kỳ",
          "Vào trong kỳ",
          "Nghỉ trong kỳ",
          "Cuối kỳ",
          "Tỉ lệ nghỉ việc (%)",
          "HĐ sắp hết hạn (<=30 ngày)",
          "HĐ Thử việc",
          "HĐ Có thời hạn",
          "HĐ Không thời hạn",
          "Chưa có HĐ");

  private static final List<String> UNIT_HEADERS =
      List.of(
          "Tên công ty",
          "Mã đơn vị",
          "Tên đơn vị",
          "Đầu kỳ",
          "Vào trong kỳ",
          "Nghỉ trong kỳ",
          "Cuối kỳ",
          "Tỉ lệ nghỉ việc (%)",
          "HĐ sắp hết hạn (<=30 ngày)",
          "HĐ Thử việc",
          "HĐ Có thời hạn",
          "HĐ Không thời hạn",
          "Chưa có HĐ");

  /** Writes Sheet 1 (company summary) and Sheet 2 (unit details). */
  public byte[] write(
      HeadcountReportResponse report, Map<UUID, List<UnitHeadcountItemResponse>> unitsByCompany) {
    List<List<Object>> companyRows = new ArrayList<>();
    for (CompanyHeadcountItemResponse c : report.companies()) {
      companyRows.add(toCompanyRow(c));
    }
    if (report.groupTotal() != null) {
      companyRows.add(toCompanyRow(report.groupTotal()));
    }

    List<List<Object>> unitRows = new ArrayList<>();
    for (CompanyHeadcountItemResponse c : report.companies()) {
      List<UnitHeadcountItemResponse> units = unitsByCompany.getOrDefault(c.companyId(), List.of());
      for (UnitHeadcountItemResponse u : units) {
        unitRows.add(toUnitRow(c.companyName(), u));
      }
    }

    return ExcelExports.workbook(
        List.of(
            new ExcelExports.SheetSpec("Tổng hợp theo công ty", COMPANY_HEADERS, companyRows),
            new ExcelExports.SheetSpec("Chi tiết theo đơn vị", UNIT_HEADERS, unitRows)));
  }

  private static List<Object> toCompanyRow(CompanyHeadcountItemResponse c) {
    return List.of(
        c.companyCode() == null ? "" : c.companyCode(),
        c.companyName(),
        statusLabel(c.companyStatus()),
        c.opening(),
        c.joined(),
        c.left(),
        c.closing(),
        c.turnoverRatePct(),
        c.expiringContracts(),
        c.contracts().probation(),
        c.contracts().fixedTerm(),
        c.contracts().indefinite(),
        c.contracts().noContract());
  }

  private static List<Object> toUnitRow(String companyName, UnitHeadcountItemResponse u) {
    return List.of(
        companyName,
        u.unitCode(),
        u.unitName(),
        u.opening(),
        u.joined(),
        u.left(),
        u.closing(),
        u.turnoverRatePct(),
        u.expiringContracts(),
        u.contracts().probation(),
        u.contracts().fixedTerm(),
        u.contracts().indefinite(),
        u.contracts().noContract());
  }

  private static String statusLabel(String status) {
    if (status == null) {
      return "";
    }
    return "ACTIVE".equals(status) ? "Đang hoạt động" : "Ngừng hoạt động";
  }
}
