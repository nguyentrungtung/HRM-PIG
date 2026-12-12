package vn.hrmpig.document.internal.entity;

/** Access level on a company document folder (BR-24): {@code VIEW < UPLOAD < MANAGE}. */
public enum FolderPermission {
  VIEW(1),
  UPLOAD(2),
  MANAGE(3);

  private final int level;

  FolderPermission(int level) {
    this.level = level;
  }

  /** Returns whether this permission level satisfies {@code required}. */
  public boolean includes(FolderPermission required) {
    return this.level >= required.level;
  }

  /** Returns the higher of {@code a} and {@code b}. */
  public static FolderPermission max(FolderPermission a, FolderPermission b) {
    if (a == null) {
      return b;
    }
    if (b == null) {
      return a;
    }
    return a.level >= b.level ? a : b;
  }
}
