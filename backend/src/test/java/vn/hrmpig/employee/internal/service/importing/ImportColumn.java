package vn.hrmpig.employee.internal.service.importing;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Columns of the employee import template (US-06, BR-07), in template order. */
public enum ImportColumn {
  /** Full name. */
  FULL_NAME("Họ tên", true, "Họ và tên đầy đủ, tối đa 150 ký tự"),
  /** Date of birth. */
  DATE_OF_BIRTH("Ngày sinh", true, "dd/mm/yyyy, trước ngày vào làm"),
  /** Gender. */
  GENDER("Giới tính", true, "Nam, Nữ hoặc Khác"),
  /** National id (CCCD). */
  NATIONAL_ID("CCCD", true, "12 chữ số; định dạng ô là Văn bản để giữ số 0 đầu"),
  /** Phone. */
  PHONE("Số điện thoại", true, "10 chữ số bắt đầu bằng 0; định dạng ô là Văn bản"),
  /** E-mail. */
  EMAIL("Email", true, "Duy nhất trong tập đoàn; dùng để đăng nhập"),
  /** Hire date. */
  HIRE_DATE("Ngày vào làm", true, "dd/mm/yyyy"),
  /** Unit code. */
  UNIT_CODE("Mã đơn vị", true, "Mã đơn vị của công ty đã chọn"),
  /** Job title. */
  JOB_TITLE("Chức danh", true, "Tối đa 100 ký tự"),
  /** Timekeeper code. */
  ATTENDANCE_CODE("Mã chấm công", false, "Duy nhất trong công ty"),
  /** Direct manager's employee code. */
  MANAGER_CODE("Mã NV quản lý", false, "Mã nhân viên đang làm việc của công ty"),
  /** Address. */
  ADDRESS("Địa chỉ", false, "Tối đa 500 ký tự"),
  /** Tax code. */
  TAX_CODE("Mã số thuế", false, "10 đến 13 chữ số"),
  /** Social insurance number. */
  SOCIAL_INSURANCE_NO("Số BHXH", false, "10 chữ số"),
  /** Bank account. */
  BANK_ACCOUNT("Số tài khoản", false, "Tối đa 30 chữ số"),
  /** Bank name. */
  BANK_NAME("Ngân hàng", false, "Tối đa 100 ký tự"),
  /** Emergency contact name. */
  EMERGENCY_NAME("Người liên hệ khẩn cấp", false, "Tối đa 150 ký tự"),
  /** Emergency contact relation. */
  EMERGENCY_RELATION("Quan hệ", false, "Tối đa 50 ký tự"),
  /** Emergency contact phone. */
  EMERGENCY_PHONE("SĐT khẩn cấp", false, "10 chữ số bắt đầu bằng 0");

  private final String title;
  private final boolean required;
  private final String hint;

  ImportColumn(String title, boolean required, String hint) {
    this.title = title;
    this.required = required;
    this.hint = hint;
  }

  /** Column name used in error reports, e.g. {@code CCCD}. */
  public String title() {
    return title;
  }

  /** Whether BR-07 requires a value. */
  public boolean required() {
    return required;
  }

  /** What to type in the column (sheet "Hướng dẫn"). */
  public String hint() {
    return hint;
  }

  /** Header cell text of the template: the title, with " *" when required. */
  public String header() {
    return required ? title + " *" : title;
  }

  /** Header row of the template. */
  public static String[] titles() {
    return Arrays.stream(values()).map(ImportColumn::header).toArray(String[]::new);
  }

  /** The column of a header cell, ignoring case, spaces and the required mark. */
  static Optional<ImportColumn> ofHeader(String text) {
    String key = normalize(text);
    return Arrays.stream(values()).filter(c -> normalize(c.title).equals(key)).findFirst();
  }

  private static String normalize(String text) {
    String t = text == null ? "" : text.strip();
    while (t.endsWith("*")) {
      t = t.substring(0, t.length() - 1).strip();
    }
    return t.toLowerCase(Locale.ROOT);
  }
}
