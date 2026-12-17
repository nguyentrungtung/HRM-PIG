package vn.hrmpig.reporting.internal.service;

import java.util.List;
import java.util.Map;

/** Maps technical audit field names to human-readable Vietnamese labels (US-51). */
final class AuditFieldLabels {

  private static final Map<String, String> LABELS =
      Map.ofEntries(
          Map.entry("FULL_NAME", "Họ và tên"),
          Map.entry("DATE_OF_BIRTH", "Ngày sinh"),
          Map.entry("GENDER", "Giới tính"),
          Map.entry("NATIONAL_ID", "CCCD"),
          Map.entry("nationalId", "CCCD"),
          Map.entry("PHONE", "Số điện thoại"),
          Map.entry("EMAIL", "Email"),
          Map.entry("HIRE_DATE", "Ngày vào làm"),
          Map.entry("UNIT", "Đơn vị"),
          Map.entry("MANAGER", "Quản lý trực tiếp"),
          Map.entry("JOB_TITLE", "Chức danh"),
          Map.entry("ATTENDANCE_CODE", "Mã chấm công"),
          Map.entry("ADDRESS", "Địa chỉ"),
          Map.entry("TAX_CODE", "Mã số thuế"),
          Map.entry("taxCode", "Mã số thuế"),
          Map.entry("SOCIAL_INSURANCE_NO", "Số BHXH"),
          Map.entry("socialInsuranceNo", "Số BHXH"),
          Map.entry("BANK_ACCOUNT", "Số tài khoản"),
          Map.entry("bankAccount", "Số tài khoản"),
          Map.entry("BANK_NAME", "Ngân hàng"),
          Map.entry("bankName", "Ngân hàng"),
          Map.entry("bankBranch", "Chi nhánh ngân hàng"),
          Map.entry("effectiveFrom", "Ngày hiệu lực"),
          Map.entry("baseSalary", "Lương cơ bản"),
          Map.entry("insuranceSalary", "Lương đóng BH"),
          Map.entry("taxableAllowance", "Phụ cấp chịu thuế"),
          Map.entry("nonTaxableAllowance", "Phụ cấp không chịu thuế"),
          Map.entry("allowanceDetail", "Chi tiết phụ cấp"),
          Map.entry("dependentsCount", "Số người phụ thuộc"),
          Map.entry("note", "Ghi chú"),
          Map.entry("IMPORT", "Nhập dữ liệu đầu kỳ"),
          Map.entry("EMERGENCY_CONTACT", "Liên hệ khẩn cấp"),
          Map.entry("DEPENDENTS", "Người phụ thuộc"),
          Map.entry("DEPENDENT_TAX_CODE", "MST người phụ thuộc"),
          Map.entry("EDUCATION", "Học vấn"),
          Map.entry("CUSTOM_VALUES", "Trường tuỳ chỉnh"),
          Map.entry("LEAVING", "Thông tin nghỉ việc"),
          Map.entry("STATUS", "Trạng thái"),
          Map.entry("NUMBER", "Số hợp đồng"),
          Map.entry("TYPE", "Loại hợp đồng"),
          Map.entry("START_DATE", "Ngày bắt đầu"),
          Map.entry("END_DATE", "Ngày kết thúc"),
          Map.entry("SCAN_DOCUMENT", "Bản scan hợp đồng"),
          Map.entry("NOTE", "Ghi chú"),
          Map.entry("TERMINATION", "Chấm dứt hợp đồng"),
          Map.entry("name", "Tên vai trò"),
          Map.entry("scope", "Phạm vi dữ liệu"),
          Map.entry("viewSensitive", "Xem dữ liệu nhạy cảm"),
          Map.entry("permissions", "Danh sách quyền"),
          Map.entry("roleId", "Vai trò"),
          Map.entry("unitId", "Đơn vị"),
          Map.entry("startDate", "Ngày bắt đầu"),
          Map.entry("endDate", "Ngày kết thúc"),
          Map.entry("jobTitle", "Chức danh"),
          Map.entry("managerId", "Quản lý trực tiếp"),
          Map.entry("status", "Trạng thái"),
          Map.entry("sessions", "Phiên đăng nhập"),
          Map.entry("manual", "Chỉnh công thủ công"),
          Map.entry("symbol", "Ký hiệu công"),
          Map.entry("workUnits", "Số công"),
          Map.entry("applyLeave", "Áp dụng phép"),
          Map.entry("reason", "Lý do"),
          Map.entry("export", "Xuất file"),
          Map.entry("companyId", "Công ty"),
          Map.entry("actorId", "Người thao tác"),
          Map.entry("systemOnly", "Tác nhân hệ thống"),
          Map.entry("entityType", "Loại đối tượng"),
          Map.entry("entityId", "Đối tượng"),
          Map.entry("employeeId", "Hồ sơ nhân sự"),
          Map.entry("action", "Hành động"),
          Map.entry("from", "Từ ngày"),
          Map.entry("to", "Đến ngày"),
          Map.entry("month", "Tháng báo cáo"),
          Map.entry("all", "Tất cả"));

  private AuditFieldLabels() {}

  static String label(String field) {
    if (field == null) {
      return "";
    }
    return LABELS.getOrDefault(field, field);
  }

  static List<String> labels(List<String> fields) {
    if (fields == null || fields.isEmpty()) {
      return List.of();
    }
    return fields.stream().map(AuditFieldLabels::label).toList();
  }
}
