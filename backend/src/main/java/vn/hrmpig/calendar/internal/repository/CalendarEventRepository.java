package vn.hrmpig.calendar.internal.repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.calendar.internal.entity.CalendarEvent;

/** Calendar events; Hibernate filters and PostgreSQL RLS restrict queries to visible companies. */
public interface CalendarEventRepository extends JpaRepository<CalendarEvent, UUID> {

  /**
   * Company events and caller-owned personal events whose base schedule starts by {@code toEnd}
   * (non-recurring events must also end at or after {@code fromStart}).
   */
  @Query(
      "select e from CalendarEvent e where e.companyId = :companyId"
          + " and (e.scope = vn.hrmpig.calendar.internal.entity.CalendarEventScope.COMPANY"
          + " or e.ownerAccountId = :accountId)"
          + " and e.startAt <= :toEnd"
          + " and (e.recurrenceRule <> vn.hrmpig.calendar.internal.entity.RecurrenceRule.NONE"
          + " or e.endAt >= :fromStart)"
          + " order by e.startAt asc, e.id asc")
  List<CalendarEvent> findCandidatesInRange(
      @Param("companyId") UUID companyId,
      @Param("accountId") UUID accountId,
      @Param("fromStart") Instant fromStart,
      @Param("toEnd") Instant toEnd);

  /** Ids of events with reminders enabled whose schedule may need reminding soon. */
  @Query(
      "select e.id from CalendarEvent e where e.remindMinutesBefore is not null"
          + " and e.startAt <= :maxStartAt"
          + " and (e.recurrenceRule <> vn.hrmpig.calendar.internal.entity.RecurrenceRule.NONE"
          + " or e.lastRemindedOccurrenceAt is null)")
  List<UUID> findReminderCandidateIds(@Param("maxStartAt") Instant maxStartAt);

  /** Locks one event without waiting if another worker already holds it. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "0"))
  @Query("select e from CalendarEvent e where e.id = :id")
  Optional<CalendarEvent> findForUpdateSkipLockedById(@Param("id") UUID id);
}
