package vn.hrmpig.notification.internal.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.notification.internal.entity.Notification;

/** In-app notifications visible to the caller (tenant filters + RLS). */
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

  /** List paged notifications for one recipient in a company, newest first. */
  Page<Notification> findByCompanyIdAndRecipientAccountIdOrderByCreatedAtDesc(
      UUID companyId, UUID recipientAccountId, Pageable pageable);

  /** List paged unread notifications for one recipient in a company, newest first. */
  Page<Notification> findByCompanyIdAndRecipientAccountIdAndReadAtIsNullOrderByCreatedAtDesc(
      UUID companyId, UUID recipientAccountId, Pageable pageable);

  /** Count unread notifications for one recipient in a company. */
  long countByCompanyIdAndRecipientAccountIdAndReadAtIsNull(
      UUID companyId, UUID recipientAccountId);

  /** Mark every unread notification of a recipient in a company as read. */
  @Modifying
  @Query(
      "update Notification n set n.readAt = :now where n.companyId = :companyId"
          + " and n.recipientAccountId = :accountId and n.readAt is null")
  int markAllRead(
      @Param("companyId") UUID companyId,
      @Param("accountId") UUID accountId,
      @Param("now") Instant now);

  /** Load notifications from an outbox batch whose email has not yet been sent. */
  List<Notification> findByIdInAndEmailSentAtIsNull(Collection<UUID> ids);

  /** Find the announcement notification row belonging to a specific recipient. */
  Optional<Notification> findByAnnouncementIdAndRecipientAccountId(
      UUID announcementId, UUID recipientAccountId);

  /** Find the recipient's notification rows for a batch of announcements. */
  List<Notification> findByAnnouncementIdInAndRecipientAccountId(
      Collection<UUID> announcementIds, UUID recipientAccountId);

  /** Count how many recipients read each announcement id in the batch. */
  @Query(
      "select n.announcementId, count(n) from Notification n"
          + " where n.announcementId in :announcementIds and n.readAt is not null"
          + " group by n.announcementId")
  List<Object[]> countReadByAnnouncementIds(@Param("announcementIds") Collection<UUID> ids);

  /** Count how many recipients have read the given announcement. */
  long countByAnnouncementIdAndReadAtIsNotNull(UUID announcementId);
}
