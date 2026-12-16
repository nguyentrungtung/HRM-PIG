package vn.hrmpig.reporting.internal.service;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.reporting.internal.dto.AuditLogItemResponse;
import vn.hrmpig.shared.excel.ExcelExports;

/** Writes filtered audit log rows to a formula-safe Excel workbook (SEC-14, US-51). */
@Component
public class AuditLogExcelWriter {

  private static final List<String> HEADERS =
      List.of(
          "Thời điểm (giờ VN)",
          "Người thao tác",
          "Địa chỉ IP",
          "Công ty",
          "Hành động",
          "Loại đối tượng",
          "Đối tượng",
          "Trường dữ liệu");

  /** Renders the given audit log rows as a formula-safe {@code .xlsx} byte array. */
  public byte[] write(List<AuditLogItemResponse> items) {
    List<List<Object>> rows =
        items.stream()
            .map(item ->
                List.<Object>of(
                    item.occurredAtDisplay(),
                    item.actorDisplay(),
                    item.ipAddress() == null || item.ipAddress().isBlank() ? "—" : item.ipAddress(),
                    item.companyName(),
                    actionLabel(item.action()),
                    entityTypeLabel(item.entityType()),
                    item.entityLabel() != null ? item.entityLabel() : item.entityId().toString(),
                    String.join(", ", item.fieldLabels())))
            .toList();
    return ExcelExports.workbook(
        List.of(new ExcelExports.SheetSpec("Nhật ký truy cập", HEADERS, rows)));
  }

  private static String actionLabel(AuditAction action) {
    return switch (action) {
      case VIEW_SENSITIVE -> "Xem dữ liệu nhạy cảm";
      case CREATE -> "Tạo mới";
      case UPDATE -> "Cập nhật";
      case DELETE -> "Xoá";
      case VIEW -> "Tra cứu";
      case EXPORT -> "Xuất dữ liệu";
    };
  }

  private static final Map<String, String> ENTITY_LABELS =
      Map.ofEntries(
          Map.entry("EMPLOYEE", "Hồ sơ nhân sự"),
          Map.entry("CONTRACT", "Hợp đồng lao động"),
          Map.entry("ASSIGNMENT", "Quá trình công tác"),
          Map.entry("DOCUMENT", "Tài liệu"),
          Map.entry("TIMESHEET", "Bảng chấm công"),
          Map.entry("TIMESHEET_DAY", "Ngày công"),
          Map.entry("ROLE", "Vai trò"),
          Map.entry("ACCOUNT", "Tài khoản"),
          Map.entry("AUDIT_LOG", "Nhật ký truy cập"),
          Map.entry("HEADCOUNT_REPORT", "Báo cáo nhân sự"));

  private static String entityTypeLabel(String entityType) {
    return ENTITY_LABELS.getOrDefault(entityType, entityType);
  }
}
