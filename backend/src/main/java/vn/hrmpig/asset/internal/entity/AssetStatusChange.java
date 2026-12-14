package vn.hrmpig.asset.internal.entity;

/** Status change that is not an assignment or a return (BR-31). */
public enum AssetStatusChange {
  MARK_BROKEN,
  MARK_LOST,
  REPAIRED,
  DISPOSE
}
