package vn.hrmpig.notification.internal.repository;

import java.util.Collection;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.notification.internal.entity.Announcement;

/** Internal announcements visible within a company (enforced by RLS and recipient filter). */
public interface AnnouncementRepository extends JpaRepository<Announcement, UUID> {

  /** Lists all announcements in a company, newest first (for company-wide creators). */
  Page<Announcement> findByCompanyIdOrderByPublishedAtDesc(UUID companyId, Pageable pageable);

  /** Lists announcements sent to {@code accountId} within {@code companyId}, newest first. */
  @Query(
      "select a from Announcement a where a.companyId = :companyId"
          + " and exists (select 1 from Notification n"
          + " where n.announcementId = a.id and n.recipientAccountId = :accountId)"
          + " order by a.publishedAt desc")
  Page<Announcement> findVisibleToRecipient(
      @Param("companyId") UUID companyId, @Param("accountId") UUID accountId, Pageable pageable);

  /** Lists announcements within a unit-scoped creator's reachable units or sent to them. */
  @Query(
      "select a from Announcement a where a.companyId = :companyId and ((a.targetType ="
          + " vn.hrmpig.notification.internal.entity.AnnouncementTargetType.UNIT and a.targetUnitId"
          + " in :unitIds) or exists (select 1 from Notification n where n.announcementId = a.id"
          + " and n.recipientAccountId = :accountId)) order by a.publishedAt desc")
  Page<Announcement> findVisibleToScopedCreator(
      @Param("companyId") UUID companyId,
      @Param("accountId") UUID accountId,
      @Param("unitIds") Collection<UUID> unitIds,
      Pageable pageable);
}
