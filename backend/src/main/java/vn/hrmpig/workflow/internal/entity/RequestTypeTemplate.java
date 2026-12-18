package vn.hrmpig.workflow.internal.entity;

import java.util.List;

/**
 * The request types every company starts with (BR-09). Fields with a key are "system" fields: the
 * leave and attendance modules will read them, so HR cannot remove or change them.
 */
public enum RequestTypeTemplate {
  ANNUAL_LEAVE("Nghỉ phép năm", leave()),
  UNPAID_LEAVE("Nghỉ không lương", leave()),
  STATUTORY_LEAVE(
      "Nghỉ chế độ",
      List.of(
          system(
              "kind",
              "Loại chế độ",
              FieldType.SELECT,
              List.of(
                  "Ốm đau",
                  "Con ốm",
                  "Thai sản",
                  "Khám thai",
                  "Dưỡng sức",
                  "Kết hôn",
                  "Con kết hôn",
                  "Tang")),
          system("period", "Từ ngày – đến ngày", FieldType.DATE_RANGE, List.of()),
          sessionFrom(),
          sessionTo(),
          system("days", "Số ngày nghỉ", FieldType.NUMBER, List.of()),
          free("Lý do", FieldType.TEXT, false))),
  LATE_EARLY(
      "Đi muộn/về sớm",
      List.of(
          system("date", "Ngày", FieldType.DATE, List.of()),
          system("kind", "Loại", FieldType.SELECT, List.of("Đi muộn", "Về sớm")),
          system("minutes", "Số phút", FieldType.NUMBER, List.of()),
          free("Lý do", FieldType.TEXT, true))),
  ATTENDANCE_EXPLANATION(
      "Giải trình chấm công",
      List.of(
          system("date", "Ngày", FieldType.DATE, List.of()),
          free("Nội dung giải trình", FieldType.TEXT, true),
          free("Đính kèm", FieldType.FILE, false))),
  OVERTIME(
      "Làm thêm giờ",
      List.of(
          system("date", "Ngày", FieldType.DATE, List.of()),
          system("hours", "Số giờ", FieldType.NUMBER, List.of()),
          free("Nội dung công việc", FieldType.TEXT, true))),
  BUSINESS_TRIP(
      "Công tác",
      List.of(
          system("period", "Từ ngày – đến ngày", FieldType.DATE_RANGE, List.of()),
          sessionFrom(),
          sessionTo(),
          system("days", "Số ngày", FieldType.NUMBER, List.of()),
          free("Địa điểm", FieldType.TEXT, true),
          free("Mục đích", FieldType.TEXT, false))),
  ADVANCE_PURCHASE(
      "Tạm ứng mua sắm",
      List.of(
          system("amount", "Số tiền (VND)", FieldType.NUMBER, List.of()),
          system(
              "category",
              "Danh mục",
              FieldType.SELECT,
              List.of("Văn phòng phẩm", "Đồ sinh hoạt", "Giấy tờ/lệ phí", "Thiết bị", "Khác")),
          system("purpose", "Mục đích", FieldType.TEXT, List.of()))),
  OUTGOING_LETTER(
      "Công văn đi",
      List.of(
          system("register_name", "Sổ công văn", FieldType.TEXT, List.of()),
          system("subject", "Trích yếu", FieldType.TEXT, List.of()),
          system("recipient", "Nơi nhận", FieldType.TEXT, List.of()))),
  MEETING_ROOM_BOOKING(
      "Đặt phòng họp",
      List.of(
          system("room", "Phòng họp", FieldType.TEXT, List.of()),
          system("title", "Tiêu đề cuộc họp", FieldType.TEXT, List.of()),
          system("slot", "Thời gian", FieldType.TEXT, List.of()))),
  PAYROLL_RUN(
      "Duyệt kỳ lương",
      List.of(
          system("month", "Kỳ lương", FieldType.TEXT, List.of()),
          system("employee_count", "Số nhân viên", FieldType.NUMBER, List.of()),
          system("total_gross", "Tổng thu nhập (VND)", FieldType.NUMBER, List.of()),
          system("total_net", "Tổng thực lĩnh (VND)", FieldType.NUMBER, List.of())));

  private final String displayName;
  private final List<FieldSpec> fields;

  RequestTypeTemplate(String displayName, List<FieldSpec> fields) {
    this.displayName = displayName;
    this.fields = List.copyOf(fields);
  }

  /** Vietnamese name of the type. */
  public String displayName() {
    return displayName;
  }

  /** Fields in order. */
  public List<FieldSpec> fields() {
    return fields;
  }

  /** Whether this template may only be submitted via its owning module (TASK-061/070/071/076). */
  public boolean systemOnly() {
    return this == ADVANCE_PURCHASE
        || this == OUTGOING_LETTER
        || this == MEETING_ROOM_BOOKING
        || this == PAYROLL_RUN;
  }

  /** Every template starts with one step: the direct manager (TASK-026). */
  public List<RouteStep> steps() {
    return List.of(RouteStep.always(ApproverKind.DIRECT_MANAGER));
  }

  private static List<FieldSpec> leave() {
    return List.of(
        system("period", "Từ ngày – đến ngày", FieldType.DATE_RANGE, List.of()),
        sessionFrom(),
        sessionTo(),
        system("days", "Số ngày nghỉ", FieldType.NUMBER, List.of()),
        free("Lý do", FieldType.TEXT, false));
  }

  /** Optional half-day choice; when sent, the server counts the days (TASK-036 AC25). */
  private static FieldSpec sessionFrom() {
    return new FieldSpec(
        "from_session", "Từ buổi", FieldType.SELECT, false, List.of("Sáng", "Chiều"));
  }

  private static FieldSpec sessionTo() {
    return new FieldSpec(
        "to_session", "Đến buổi", FieldType.SELECT, false, List.of("Sáng", "Chiều"));
  }

  private static FieldSpec system(
      String systemKey, String label, FieldType type, List<String> options) {
    return new FieldSpec(systemKey, label, type, true, options);
  }

  private static FieldSpec free(String label, FieldType type, boolean required) {
    return new FieldSpec(null, label, type, required, List.of());
  }

  /**
   * One field of a template.
   *
   * @param systemKey system key, or {@code null} for a field HR may change
   * @param label label
   * @param type kind of value
   * @param required must be filled in
   * @param options choices of a select
   */
  public record FieldSpec(
      String systemKey, String label, FieldType type, boolean required, List<String> options) {}
}
