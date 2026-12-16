package vn.hrmpig.payroll.internal.service.formula;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import vn.hrmpig.payroll.internal.dto.SystemVariableResponse.Group;
import vn.hrmpig.payroll.internal.dto.SystemVariableResponse.ValueKind;

/** Allowed system variables for payroll formulas (BR-26, US-30, US-31). */
public final class SystemVariables {

  /** Metadata of one system variable. */
  public record VariableDef(
      String code, String label, Group group, ValueKind valueKind, String description) {}

  public static final List<VariableDef> ALL =
      List.of(
          new VariableDef(
              "luong_co_ban",
              "Lương cơ bản",
              Group.SALARY,
              ValueKind.MONEY,
              "Lương cơ bản theo hồ sơ lương nhân viên"),
          new VariableDef(
              "luong_dong_bh",
              "Lương đóng bảo hiểm",
              Group.SALARY,
              ValueKind.MONEY,
              "Mức lương làm căn cứ đóng BHXH/BHYT/BHTN"),
          new VariableDef(
              "phu_cap",
              "Phụ cấp chịu thuế",
              Group.SALARY,
              ValueKind.MONEY,
              "Tổng phụ cấp chịu thuế TNCN"),
          new VariableDef(
              "phu_cap_khong_chiu_thue",
              "Phụ cấp không chịu thuế",
              Group.SALARY,
              ValueKind.MONEY,
              "Tổng phụ cấp được miễn thuế TNCN"),
          new VariableDef(
              "so_nguoi_phu_thuoc",
              "Số người phụ thuộc",
              Group.SALARY,
              ValueKind.NUMBER,
              "Số người phụ thuộc giảm trừ gia cảnh"),
          new VariableDef(
              "thuong", "Thưởng", Group.SALARY, ValueKind.MONEY, "Khoản thưởng trong kỳ lương"),
          new VariableDef(
              "khau_tru_khac",
              "Khấu trừ khác",
              Group.SALARY,
              ValueKind.MONEY,
              "Khoản khấu trừ khác trong kỳ lương"),
          new VariableDef(
              "cong_chuan",
              "Công chuẩn",
              Group.ATTENDANCE,
              ValueKind.NUMBER,
              "Số ngày công chuẩn của tháng"),
          new VariableDef(
              "cong_thuc_te",
              "Công thực tế",
              Group.ATTENDANCE,
              ValueKind.NUMBER,
              "Số ngày công đi làm thực tế trong tháng"),
          new VariableDef(
              "cong_huong_luong",
              "Công hưởng lương",
              Group.ATTENDANCE,
              ValueKind.NUMBER,
              "Công thực tế cộng nghỉ phép có lương và ngày lễ"),
          new VariableDef(
              "cong_phep",
              "Công nghỉ phép",
              Group.ATTENDANCE,
              ValueKind.NUMBER,
              "Số ngày nghỉ phép năm hưởng lương"),
          new VariableDef(
              "cong_le",
              "Công ngày lễ",
              Group.ATTENDANCE,
              ValueKind.NUMBER,
              "Số ngày nghỉ lễ hưởng nguyên lương"),
          new VariableDef(
              "cong_khong_luong",
              "Công nghỉ không lương",
              Group.ATTENDANCE,
              ValueKind.NUMBER,
              "Số ngày nghỉ không hưởng lương"),
          new VariableDef(
              "so_phut_di_muon",
              "Phút đi muộn",
              Group.ATTENDANCE,
              ValueKind.NUMBER,
              "Tổng số phút đi muộn trong tháng"),
          new VariableDef(
              "so_phut_ve_som",
              "Phút về sớm",
              Group.ATTENDANCE,
              ValueKind.NUMBER,
              "Tổng số phút về sớm trong tháng"),
          new VariableDef(
              "gio_lam_them_ngay_thuong",
              "Giờ OT ngày thường",
              Group.ATTENDANCE,
              ValueKind.NUMBER,
              "Số giờ làm thêm ngày thường được duyệt"),
          new VariableDef(
              "gio_lam_them_ngay_nghi",
              "Giờ OT ngày nghỉ",
              Group.ATTENDANCE,
              ValueKind.NUMBER,
              "Số giờ làm thêm ngày nghỉ hằng tuần được duyệt"),
          new VariableDef(
              "gio_lam_them_ngay_le",
              "Giờ OT ngày lễ",
              Group.ATTENDANCE,
              ValueKind.NUMBER,
              "Số giờ làm thêm ngày lễ được duyệt"),
          new VariableDef(
              "he_so_ot_ngay_thuong",
              "Hệ số OT ngày thường",
              Group.CONFIG,
              ValueKind.RATE,
              "Hệ số quy đổi làm thêm ngày thường (mặc định 1.5)"),
          new VariableDef(
              "he_so_ot_ngay_nghi",
              "Hệ số OT ngày nghỉ",
              Group.CONFIG,
              ValueKind.RATE,
              "Hệ số quy đổi làm thêm ngày nghỉ hằng tuần (mặc định 2.0)"),
          new VariableDef(
              "he_so_ot_ngay_le",
              "Hệ số OT ngày lễ",
              Group.CONFIG,
              ValueKind.RATE,
              "Hệ số quy đổi làm thêm ngày lễ (mặc định 3.0)"),
          new VariableDef(
              "ty_le_bhxh_nld",
              "Tỷ lệ BHXH NLĐ",
              Group.CONFIG,
              ValueKind.RATE,
              "Tỷ lệ đóng BHXH của người lao động dạng thập phân"),
          new VariableDef(
              "ty_le_bhyt_nld",
              "Tỷ lệ BHYT NLĐ",
              Group.CONFIG,
              ValueKind.RATE,
              "Tỷ lệ đóng BHYT của người lao động dạng thập phân"),
          new VariableDef(
              "ty_le_bhtn_nld",
              "Tỷ lệ BHTN NLĐ",
              Group.CONFIG,
              ValueKind.RATE,
              "Tỷ lệ đóng BHTN của người lao động dạng thập phân"),
          new VariableDef(
              "tran_bhxh_bhyt",
              "Trần BHXH/BHYT",
              Group.CONFIG,
              ValueKind.MONEY,
              "Mức lương trần đóng BHXH (tương thích ngược BHXH/BHYT)"),
          new VariableDef(
              "tran_bhyt", "Trần BHYT", Group.CONFIG, ValueKind.MONEY, "Mức lương trần đóng BHYT"),
          new VariableDef(
              "tran_bhtn", "Trần BHTN", Group.CONFIG, ValueKind.MONEY, "Mức lương trần đóng BHTN"),
          new VariableDef(
              "giam_tru_ban_than",
              "Giảm trừ bản thân",
              Group.CONFIG,
              ValueKind.MONEY,
              "Mức giảm trừ gia cảnh cho bản thân"),
          new VariableDef(
              "giam_tru_phu_thuoc",
              "Giảm trừ người phụ thuộc",
              Group.CONFIG,
              ValueKind.MONEY,
              "Mức giảm trừ gia cảnh cho mỗi người phụ thuộc"));

  public static final Map<String, VariableDef> BY_CODE =
      ALL.stream().collect(Collectors.toUnmodifiableMap(VariableDef::code, v -> v));

  public static final Set<String> ALL_CODES = BY_CODE.keySet();

  public static final Set<String> RESERVED_KEYWORDS =
      Set.of("min", "max", "round", "if", "pit", "and", "or");

  public static final Set<String> INSURANCE_CONFIG_CODES =
      Set.of(
          "ty_le_bhxh_nld",
          "ty_le_bhyt_nld",
          "ty_le_bhtn_nld",
          "tran_bhxh_bhyt",
          "tran_bhyt",
          "tran_bhtn");

  public static final Set<String> DEDUCTION_CONFIG_CODES =
      Set.of("giam_tru_ban_than", "giam_tru_phu_thuoc");

  private SystemVariables() {}

  /** Returns {@code true} when {@code code} is a built-in system variable. */
  public static boolean isSystemVariable(String code) {
    return ALL_CODES.contains(code);
  }

  /** Returns {@code true} when {@code code} collides with a system variable or keyword. */
  public static boolean isReserved(String code) {
    return ALL_CODES.contains(code) || RESERVED_KEYWORDS.contains(code);
  }
}
