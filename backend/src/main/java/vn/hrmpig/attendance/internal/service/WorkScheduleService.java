package vn.hrmpig.attendance.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.HolidayItem;
import vn.hrmpig.attendance.internal.dto.HolidayRequest;
import vn.hrmpig.attendance.internal.dto.HolidayResponse;
import vn.hrmpig.attendance.internal.dto.WorkScheduleRequest;
import vn.hrmpig.attendance.internal.dto.WorkScheduleResponse;
import vn.hrmpig.attendance.internal.entity.Holiday;
import vn.hrmpig.attendance.internal.repository.HolidayRepository;
import vn.hrmpig.attendance.internal.service.schedule.WorkCalendarCalculator;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/** Manages weekly days off, yearly holidays and monthly standard workdays (US-19, BR-15). */
@Service
public class WorkScheduleService {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final UUID NO_ID = new UUID(0L, 0L);

  private final HolidayRepository holidays;
  private final OrganizationFacade organization;
  private final AttendanceGuard guard;
  private final Clock clock;

  /** Wires repository, organization facade, guard and clock. */
  public WorkScheduleService(
      HolidayRepository holidays,
      OrganizationFacade organization,
      AttendanceGuard guard,
      Clock clock) {
    this.holidays = holidays;
    this.organization = organization;
    this.guard = guard;
    this.clock = clock;
  }

  /** Reads weekly days off and monthly standard workdays for {@code year-month}. */
  @Transactional(readOnly = true)
  public WorkScheduleResponse getSchedule(UUID companyId, Integer yearParam, Integer monthParam) {
    guard.checkView(companyId);
    List<Integer> daysOff =
        organization
            .weeklyDaysOff(companyId)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found"));
    YearMonth ym = resolveMonth(yearParam, monthParam);
    int workdays = computeStandardWorkdays(companyId, ym, daysOff);
    return new WorkScheduleResponse(companyId, daysOff, ym.getYear(), ym.getMonthValue(), workdays);
  }

  /** Replaces weekly days off of {@code companyId} (HR permission, no system-admin needed). */
  @Transactional
  public WorkScheduleResponse updateSchedule(UUID companyId, WorkScheduleRequest request) {
    guard.checkManage(companyId);
    List<Integer> updated = organization.updateWeeklyDaysOff(companyId, request.weeklyDaysOff());
    YearMonth ym = YearMonth.now(clock.withZone(VN_ZONE));
    int workdays = computeStandardWorkdays(companyId, ym, updated);
    return new WorkScheduleResponse(companyId, updated, ym.getYear(), ym.getMonthValue(), workdays);
  }

  /** Standard workdays of {@code month} for internal/facade callers. */
  @Transactional(readOnly = true)
  public int standardWorkdays(UUID companyId, YearMonth month) {
    List<Integer> daysOff =
        organization
            .weeklyDaysOff(companyId)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found"));
    return computeStandardWorkdays(companyId, month, daysOff);
  }

  /** Holidays of {@code companyId} in {@code [from, to]} for internal/facade callers. */
  @Transactional(readOnly = true)
  public List<HolidayItem> holidaysBetween(UUID companyId, LocalDate from, LocalDate to) {
    return holidays
        .findByCompanyIdAndHolidayDateBetweenOrderByHolidayDateAsc(companyId, from, to)
        .stream()
        .map(h -> new HolidayItem(h.getId(), h.getHolidayDate(), h.getName(), h.getKind().name()))
        .toList();
  }

  /** Lists holidays of {@code companyId} in {@code year}. */
  @Transactional(readOnly = true)
  public List<HolidayResponse> listHolidays(UUID companyId, Integer yearParam) {
    guard.checkView(companyId);
    checkCompanyVisible(companyId);
    int year = yearParam != null ? yearParam : LocalDate.now(clock.withZone(VN_ZONE)).getYear();
    return holidays
        .findByCompanyIdAndHolidayDateBetweenOrderByHolidayDateAsc(
            companyId, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
        .stream()
        .map(WorkScheduleService::toHolidayResponse)
        .toList();
  }

  /** Creates a holiday in {@code companyId}. */
  @Transactional
  public HolidayResponse createHoliday(UUID companyId, HolidayRequest request) {
    guard.checkManage(companyId);
    checkCompanyVisible(companyId);
    checkUniqueDate(companyId, request.holidayDate(), NO_ID);
    Holiday holiday =
        new Holiday(
            organization.groupId(), companyId, request.holidayDate(), request.name().strip());
    holiday.setKind(request.kind());
    Holiday created = holidays.saveAndFlush(holiday);
    return toHolidayResponse(created);
  }

  /** Updates a holiday. */
  @Transactional
  public HolidayResponse updateHoliday(UUID id, HolidayRequest request) {
    Holiday holiday = loadHoliday(id);
    guard.checkManage(holiday.getCompanyId());
    StaleEdits.check(request.version(), holiday.getVersion());
    checkUniqueDate(holiday.getCompanyId(), request.holidayDate(), holiday.getId());
    holiday.apply(request.holidayDate(), request.name().strip());
    holiday.setKind(request.kind());
    return toHolidayResponse(holidays.saveAndFlush(holiday));
  }

  /** Deletes a holiday. */
  @Transactional
  public void deleteHoliday(UUID id) {
    Holiday holiday = loadHoliday(id);
    guard.checkDelete(holiday.getCompanyId());
    holidays.delete(holiday);
    holidays.flush();
  }

  private int computeStandardWorkdays(UUID companyId, YearMonth ym, List<Integer> daysOff) {
    Set<LocalDate> holidayDates =
        holidays
            .findByCompanyIdAndHolidayDateBetweenOrderByHolidayDateAsc(
                companyId, ym.atDay(1), ym.atEndOfMonth())
            .stream()
            .map(Holiday::getHolidayDate)
            .collect(Collectors.toSet());
    return WorkCalendarCalculator.standardWorkdays(ym, Set.copyOf(daysOff), holidayDates);
  }

  private YearMonth resolveMonth(Integer yearParam, Integer monthParam) {
    YearMonth now = YearMonth.now(clock.withZone(VN_ZONE));
    int year = yearParam != null ? yearParam : now.getYear();
    int month = monthParam != null ? monthParam : now.getMonthValue();
    if (month < 1 || month > 12 || year < 2000 || year > 2100) {
      throw new BusinessException(CommonErrorCode.VALIDATION_FAILED, "Invalid year or month");
    }
    return YearMonth.of(year, month);
  }

  private Holiday loadHoliday(UUID id) {
    return holidays
        .findById(id)
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Holiday not found"));
  }

  private void checkCompanyVisible(UUID companyId) {
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }

  private void checkUniqueDate(UUID companyId, LocalDate date, UUID exceptId) {
    if (holidays.existsByCompanyIdAndHolidayDateAndIdNot(companyId, date, exceptId)) {
      throw new BusinessException(AttendanceErrorCode.DUPLICATE_HOLIDAY_DATE);
    }
  }

  private static HolidayResponse toHolidayResponse(Holiday h) {
    return new HolidayResponse(
        h.getId(), h.getCompanyId(), h.getHolidayDate(), h.getName(), h.getKind(), h.getVersion());
  }
}
