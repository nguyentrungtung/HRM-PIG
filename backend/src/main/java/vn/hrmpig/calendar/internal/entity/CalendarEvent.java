package vn.hrmpig.calendar.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Company or personal calendar event with optional recurrence and reminder offset (BR-36). */
@Entity
@Table(name = "cal_event")
public class CalendarEvent extends CompanyScopedEntity {

  @Enumerated(EnumType.STRING)
  @Column(name = "scope", nullable = false, updatable = false, length = 16)
  private CalendarEventScope scope;

  @Column(name = "owner_account_id", nullable = false, updatable = false)
  private UUID ownerAccountId;

  @Column(name = "title", nullable = false, length = 200)
  private String title;

  @Column(name = "description", length = 2000)
  private String description;

  @Column(name = "location", length = 200)
  private String location;

  @Column(name = "start_at", nullable = false)
  private Instant startAt;

  @Column(name = "end_at", nullable = false)
  private Instant endAt;

  @Column(name = "all_day", nullable = false)
  private boolean allDay;

  @Enumerated(EnumType.STRING)
  @Column(name = "recurrence_rule", nullable = false, length = 16)
  private RecurrenceRule recurrenceRule;

  @Column(name = "recurrence_until")
  private LocalDate recurrenceUntil;

  @Column(name = "remind_minutes_before")
  private Integer remindMinutesBefore;

  @Enumerated(EnumType.STRING)
  @Column(name = "audience_type", nullable = false, length = 16)
  private CalendarAudienceType audienceType;

  @Column(name = "last_reminded_occurrence_at")
  private Instant lastRemindedOccurrenceAt;

  @Column(name = "booking_id", updatable = false)
  private UUID bookingId;

  /** For JPA only. */
  protected CalendarEvent() {}

  /** Creates a new calendar event. */
  public CalendarEvent(
      UUID groupId,
      UUID companyId,
      CalendarEventScope scope,
      UUID ownerAccountId,
      Details details) {
    super(groupId, companyId);
    this.scope = scope;
    this.ownerAccountId = ownerAccountId;
    apply(details);
  }

  /** Mutable properties of a calendar event. */
  public record Details(
      String title,
      String description,
      String location,
      Instant startAt,
      Instant endAt,
      boolean allDay,
      RecurrenceRule recurrenceRule,
      LocalDate recurrenceUntil,
      Integer remindMinutesBefore,
      CalendarAudienceType audienceType) {}

  /** Updates mutable fields of this event. */
  public void apply(Details details) {
    this.title = details.title();
    this.description = details.description();
    this.location = details.location();
    this.startAt = details.startAt();
    this.endAt = details.endAt();
    this.allDay = details.allDay();
    this.recurrenceRule = details.recurrenceRule();
    this.recurrenceUntil = details.recurrenceUntil();
    this.remindMinutesBefore = details.remindMinutesBefore();
    this.audienceType = details.audienceType();
  }

  /** Marks this event as the attendees' view of room booking {@code id} (TASK-070). */
  public void linkBooking(UUID id) {
    this.bookingId = id;
  }

  /** Records the latest occurrence start for which a reminder has been published. */
  public void markReminded(Instant occurrenceStart) {
    this.lastRemindedOccurrenceAt = occurrenceStart;
  }

  /** Resets reminder tracking when schedule or reminder offset changes. */
  public void resetReminderState() {
    this.lastRemindedOccurrenceAt = null;
  }

  public CalendarEventScope getScope() {
    return scope;
  }

  public UUID getOwnerAccountId() {
    return ownerAccountId;
  }

  public String getTitle() {
    return title;
  }

  public String getDescription() {
    return description;
  }

  public String getLocation() {
    return location;
  }

  public Instant getStartAt() {
    return startAt;
  }

  public Instant getEndAt() {
    return endAt;
  }

  public boolean isAllDay() {
    return allDay;
  }

  public RecurrenceRule getRecurrenceRule() {
    return recurrenceRule;
  }

  public LocalDate getRecurrenceUntil() {
    return recurrenceUntil;
  }

  public Integer getRemindMinutesBefore() {
    return remindMinutesBefore;
  }

  public CalendarAudienceType getAudienceType() {
    return audienceType;
  }

  public UUID getBookingId() {
    return bookingId;
  }

  public Instant getLastRemindedOccurrenceAt() {
    return lastRemindedOccurrenceAt;
  }
}
