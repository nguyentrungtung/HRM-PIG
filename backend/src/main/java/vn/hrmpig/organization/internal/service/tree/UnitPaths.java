package vn.hrmpig.organization.internal.service.tree;

import java.util.UUID;

/** Materialized-path rules of the unit tree ({@code /<root>/…/<id>/}, ADR-0003). */
public final class UnitPaths {

  private UnitPaths() {}

  /** Path of a unit with {@code id} under a parent whose path is {@code parentPath} (or root). */
  public static String child(String parentPath, UUID id) {
    return (parentPath == null ? "/" : parentPath) + id + "/";
  }

  /** True when {@code candidatePath} is the unit at {@code path} or one of its descendants. */
  public static boolean isSelfOrDescendant(String candidatePath, String path) {
    return candidatePath.startsWith(path);
  }
}
