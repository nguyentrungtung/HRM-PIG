package vn.hrmpig.asset.internal.entity;

/** Status of an asset (BR-31): Trong kho, Đang dùng, Hỏng, Mất, Thanh lý. */
public enum AssetStatus {
  IN_STOCK,
  IN_USE,
  BROKEN,
  LOST,
  DISPOSED
}
