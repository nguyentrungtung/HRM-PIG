package vn.hrmpig.identity;

/** What a role may do on a {@link Feature} (BR-02: view / create / update / delete / approve). */
public enum Action {
  /** Xem. */
  VIEW,
  /** Tạo. */
  CREATE,
  /** Sửa. */
  UPDATE,
  /** Xoá. */
  DELETE,
  /** Duyệt. */
  APPROVE
}
