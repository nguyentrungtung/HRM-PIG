package vn.hrmpig.organization.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.organization.internal.entity.Unit;

/** Units visible to the caller (tenant filters + RLS). */
public interface UnitRepository extends JpaRepository<Unit, UUID> {

  /** Every unit across visible companies, sorted by name. */
  List<Unit> findAllByOrderByNameAsc();

  /** Every unit of a company, a flat list the client turns into a tree. */
  List<Unit> findByCompanyIdOrderByNameAsc(UUID companyId);

  /** Code already used by another unit of the company (case-insensitive, AC5). */
  boolean existsByCompanyIdAndCodeIgnoreCaseAndIdNot(UUID companyId, String code, UUID exceptId);

  /** Company of a unit, without loading the unit into the persistence context. */
  @Query("select u.companyId from Unit u where u.id = :id")
  Optional<UUID> findCompanyIdById(@Param("id") UUID id);

  /** Path of a unit, without loading it. */
  @Query("select u.unitPath from Unit u where u.id = :id")
  Optional<String> findPathById(@Param("id") UUID id);

  /** Ids of the units whose path starts with {@code path}: a unit and its whole subtree. */
  @Query("select u.id from Unit u where u.unitPath like concat(:path, '%')")
  List<UUID> findIdsUnderPath(@Param("path") String path);

  /** Ids of visible units whose name matches {@code pattern} (case- and accent-insensitive). */
  @Query(
      value =
          "select u.id from org_unit u where unaccent(lower(u.name)) like unaccent(:pattern)"
              + " escape '\\'",
      nativeQuery = true)
  List<UUID> findIdsByNameUnaccent(@Param("pattern") String pattern);

  /** The unit still has sub-units. */
  boolean existsByParentId(UUID parentId);

  /**
   * Rewrites the path prefix {@code oldPath} to {@code newPath} for a unit and all its descendants
   * (AC7). One statement, same transaction as the parent change.
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      value =
          "update org_unit set unit_path = :newPath || substr(unit_path, length(:oldPath) + 1)"
              + " where company_id = :companyId and unit_path like :oldPath || '%'",
      nativeQuery = true)
  int rebaseSubtree(
      @Param("companyId") UUID companyId,
      @Param("oldPath") String oldPath,
      @Param("newPath") String newPath);
}
