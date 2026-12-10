package vn.hrmpig.organization.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.hibernate.id.uuid.UuidVersion7Strategy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.organization.internal.entity.OrgGroup;

/** Groups (no tenant filter: the group is above the tenants). */
public interface GroupRepository extends JpaRepository<OrgGroup, UUID> {

  /** The oldest group — the installation's group (Q1). */
  Optional<OrgGroup> findFirstByOrderByCreatedAtAsc();

  /**
   * Creates the group unless one with this code exists — atomic, so instances starting together on
   * an empty database never fail (TASK-049 AC8).
   */
  default void insertIfAbsent(String code, String name) {
    insertIfAbsent(UuidVersion7Strategy.INSTANCE.generateUuid(null), code, name);
  }

  /** Same as {@link #insertIfAbsent(String, String)} with an explicit id (UUIDv7, ADR-0008). */
  @Modifying
  @Query(
      value =
          "insert into org_group (id, code, name, created_at, updated_at, version)"
              + " values (:id, :code, :name, now(), now(), 0) on conflict do nothing",
      nativeQuery = true)
  void insertIfAbsent(@Param("id") UUID id, @Param("code") String code, @Param("name") String name);
}
