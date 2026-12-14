package vn.hrmpig.asset.internal.dto;

import java.util.List;
import java.util.UUID;

/**
 * Query parameters of {@code GET /assets}, bound by name.
 *
 * @param typeId only this type
 * @param status only this status (parsed by {@link AssetFilter#of})
 * @param unitId only assets placed at this unit
 * @param holderEmployeeId only assets this employee holds
 * @param q text in code, name or serial
 * @param ids exactly these assets (label sheet)
 * @param page zero-based page, 0 when absent
 * @param size page size, 20 when absent
 */
public record AssetQuery(
    UUID typeId,
    String status,
    UUID unitId,
    UUID holderEmployeeId,
    String q,
    List<UUID> ids,
    Integer page,
    Integer size) {

  private static final int DEFAULT_SIZE = 20;

  /** The filter these parameters describe. */
  public AssetFilter filter() {
    return AssetFilter.of(typeId, status, unitId, holderEmployeeId, q, ids);
  }

  /** Zero-based page, 0 when absent. */
  public int pageOrDefault() {
    return page == null ? 0 : page;
  }

  /** Page size, 20 when absent. */
  public int sizeOrDefault() {
    return size == null ? DEFAULT_SIZE : size;
  }
}
