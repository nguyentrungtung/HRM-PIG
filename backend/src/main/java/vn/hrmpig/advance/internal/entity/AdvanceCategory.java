package vn.hrmpig.advance.internal.entity;

/** Fixed purchasing advance categories (BR-45, TASK-061). */
public enum AdvanceCategory {
  STATIONERY("Văn phòng phẩm"),
  SUPPLIES("Đồ sinh hoạt"),
  FEES("Giấy tờ/lệ phí"),
  EQUIPMENT("Thiết bị"),
  OTHER("Khác");

  private final String displayName;

  AdvanceCategory(String displayName) {
    this.displayName = displayName;
  }

  /** Vietnamese label matching the {@code ADVANCE_PURCHASE} workflow template option. */
  public String displayName() {
    return displayName;
  }
}
