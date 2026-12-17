package vn.hrmpig.calendar.internal.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.calendar.internal.entity.AttendeeTargetType;
import vn.hrmpig.calendar.internal.entity.CalendarAttendee;
import vn.hrmpig.calendar.internal.entity.CalendarAudienceType;
import vn.hrmpig.calendar.internal.entity.CalendarEvent;
import vn.hrmpig.calendar.internal.entity.CalendarEventScope;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;
import vn.hrmpig.calendar.internal.entity.RecurrenceRule;
import vn.hrmpig.calendar.internal.repository.CalendarAttendeeRepository;
import vn.hrmpig.calendar.internal.repository.CalendarEventRepository;
import vn.hrmpig.calendar.internal.repository.MeetingRoomRepository;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Seeds sample company events (weekly standup + unit training) and a personal reminder for each
 * demo company (TASK-050, TASK-069), plus two meeting rooms, one needing approval (TASK-070).
 */
@Component
@DevSeedOnly
class CalendarDevSeed implements DevSeedStep {

  private static final int ORDER = 85;

  private final CalendarEventRepository events;
  private final CalendarAttendeeRepository attendees;
  private final MeetingRoomRepository rooms;
  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final Clock clock;

  CalendarDevSeed(
      CalendarEventRepository events,
      CalendarAttendeeRepository attendees,
      MeetingRoomRepository rooms,
      OrganizationFacade organization,
      EmployeeFacade employees,
      Clock clock) {
    this.events = events;
    this.attendees = attendees;
    this.rooms = rooms;
    this.organization = organization;
    this.employees = employees;
    this.clock = clock;
  }

  @Override
  public int order() {
    return ORDER;
  }

  @Override
  public void seed(DevSeedContext context) {
    UUID groupId = organization.groupId();
    LocalDate today = LocalDate.now(clock.withZone(RecurrenceExpander.VN_ZONE));
    for (String companyCode : context.companyCodes()) {
      UUID companyId = context.company(companyCode);
      seedRooms(groupId, companyId);
      UUID hrAccount = accountOf(context.accountHolder(companyCode, "hr"));
      UUID staffAccount =
          accountOf(context.accountHolder(companyCode, DevSeedContext.STAFF_PREFIX));
      UUID unitId = context.managedUnit(companyCode);
      if (hrAccount == null || staffAccount == null) {
        continue;
      }
      seedCompanyEvents(groupId, companyId, hrAccount, unitId, today);
      seedPersonalReminder(groupId, companyId, staffAccount, today);
    }
  }

  private void seedCompanyEvents(
      UUID groupId, UUID companyId, UUID hrAccount, UUID unitId, LocalDate today) {
    LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    events.save(
        new CalendarEvent(
            groupId,
            companyId,
            CalendarEventScope.COMPANY,
            hrAccount,
            new CalendarEvent.Details(
                "Giao ban đầu tuần",
                "Điểm tin tuần và mục tiêu phòng ban",
                "Phòng họp chính",
                atVn(monday, 9, 0),
                atVn(monday, 9, 30),
                false,
                RecurrenceRule.WEEKLY,
                null,
                15,
                CalendarAudienceType.COMPANY)));

    LocalDate trainingDay = today.plusDays(3);
    CalendarEvent training =
        events.save(
            new CalendarEvent(
                groupId,
                companyId,
                CalendarEventScope.COMPANY,
                hrAccount,
                new CalendarEvent.Details(
                    "Đào tạo an toàn lao động",
                    "Tập huấn PCCC và quy trình an toàn",
                    "Hội trường tầng 2",
                    atVn(trainingDay, 14, 0),
                    atVn(trainingDay, 15, 30),
                    false,
                    RecurrenceRule.NONE,
                    null,
                    30,
                    CalendarAudienceType.TARGETED)));
    attendees.saveAll(
        List.of(
            new CalendarAttendee(
                groupId, companyId, training.getId(), AttendeeTargetType.UNIT, unitId)));
  }

  private void seedPersonalReminder(
      UUID groupId, UUID companyId, UUID staffAccount, LocalDate today) {
    LocalDate tomorrow = today.plusDays(1);
    events.save(
        new CalendarEvent(
            groupId,
            companyId,
            CalendarEventScope.PERSONAL,
            staffAccount,
            new CalendarEvent.Details(
                "Nộp báo cáo công việc",
                "Tổng hợp kết quả tuần gửi quản lý trực tiếp",
                null,
                atVn(tomorrow, 16, 0),
                atVn(tomorrow, 16, 30),
                false,
                RecurrenceRule.NONE,
                null,
                15,
                CalendarAudienceType.SELF)));
  }

  private void seedRooms(UUID groupId, UUID companyId) {
    List<MeetingRoom.Details> samples =
        List.of(
            new MeetingRoom.Details(
                "Phòng họp 1", 8, "Máy chiếu, bảng trắng", "Tầng 2", false, true),
            new MeetingRoom.Details(
                "Phòng VIP", 12, "Màn hình 75\", hội nghị trực tuyến", "Tầng 5", true, true));
    for (MeetingRoom.Details details : samples) {
      if (!rooms.existsByCompanyIdAndNameIgnoreCase(companyId, details.name())) {
        rooms.save(new MeetingRoom(groupId, companyId, details));
      }
    }
  }

  private UUID accountOf(UUID employeeId) {
    return employees.profile(employeeId).map(EmployeeProfile::accountId).orElse(null);
  }

  private static Instant atVn(LocalDate date, int hour, int minute) {
    return ZonedDateTime.of(date, LocalTime.of(hour, minute), RecurrenceExpander.VN_ZONE)
        .toInstant();
  }
}
