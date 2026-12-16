package vn.hrmpig.calendar.internal.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import vn.hrmpig.attendance.AttendanceFacade;
import vn.hrmpig.attendance.HolidayItem;
import vn.hrmpig.calendar.internal.dto.CalendarOccurrenceResponse;
import vn.hrmpig.calendar.internal.dto.EventSourceType;
import vn.hrmpig.calendar.internal.entity.RecurrenceRule;
import vn.hrmpig.document.DocumentFacade;
import vn.hrmpig.document.ExpiringDocumentItem;
import vn.hrmpig.employee.BirthdayItem;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.employee.ExpiringContractItem;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.workflow.WorkflowFacade;
import vn.hrmpig.workflow.WorkflowFacade.ApprovedRequest;

/** Builds BR-36 read-only auto-events from workflow, attendance, employee, and document modules. */
@Component
class CalendarAutoEventProvider {

  private static final Set<String> LEAVE_TEMPLATES =
      Set.of("ANNUAL_LEAVE", "UNPAID_LEAVE", "STATUTORY_LEAVE");

  private final WorkflowFacade workflow;
  private final AttendanceFacade attendance;
  private final EmployeeFacade employees;
  private final DocumentFacade documents;

  CalendarAutoEventProvider(
      WorkflowFacade workflow,
      AttendanceFacade attendance,
      EmployeeFacade employees,
      DocumentFacade documents) {
    this.workflow = workflow;
    this.attendance = attendance;
    this.employees = employees;
    this.documents = documents;
  }

  void append(
      List<CalendarOccurrenceResponse> out,
      UUID companyId,
      CallerAccess caller,
      LocalDate from,
      LocalDate to,
      Set<EventSourceType> layers) {
    if (layers.contains(EventSourceType.LEAVE)) {
      appendLeaves(out, companyId, caller, from, to);
    }
    if (layers.contains(EventSourceType.HOLIDAY)) {
      appendHolidays(out, companyId, from, to);
    }
    if (layers.contains(EventSourceType.BIRTHDAY)) {
      appendBirthdays(out, companyId, from, to);
    }
    if (layers.contains(EventSourceType.CONTRACT_EXPIRY)
        && caller.can(companyId, Feature.EMPLOYEES, Action.UPDATE)) {
      appendContracts(out, companyId, caller, from, to);
    }
    if (layers.contains(EventSourceType.DOCUMENT_EXPIRY)
        && caller.can(companyId, Feature.DOCUMENTS, Action.UPDATE)) {
      appendDocuments(out, companyId, caller, from, to);
    }
  }

  private void appendLeaves(
      List<CalendarOccurrenceResponse> out,
      UUID companyId,
      CallerAccess caller,
      LocalDate from,
      LocalDate to) {
    List<ApprovedRequest> approved = workflow.approvedRequests(companyId, from, to);
    if (approved.isEmpty()) {
      return;
    }
    Map<UUID, EmployeeProfile> profiles =
        employees.activeProfiles(companyId).stream()
            .collect(Collectors.toMap(EmployeeProfile::id, Function.identity(), (a, b) -> a));
    UUID callerEmpId =
        profiles.values().stream()
            .filter(p -> caller.accountId().equals(p.accountId()))
            .map(EmployeeProfile::id)
            .findFirst()
            .orElse(null);

    for (ApprovedRequest req : approved) {
      if (!LEAVE_TEMPLATES.contains(req.templateCode())) {
        continue;
      }
      EmployeeProfile owner = profiles.get(req.employeeId());
      if (!canSeeLeave(caller, callerEmpId, companyId, owner)) {
        continue;
      }
      String title = owner == null ? "Nghỉ phép" : "Nghỉ phép — " + owner.fullName();
      out.add(
          allDay(
              new AllDaySpec(
                  "leave:" + req.requestId(),
                  req.requestId(),
                  EventSourceType.LEAVE,
                  title,
                  leaveDescription(req)),
              req.from(),
              req.to()));
    }
  }

  private static boolean canSeeLeave(
      CallerAccess caller, UUID callerEmpId, UUID companyId, EmployeeProfile owner) {
    if (owner == null) {
      return false;
    }
    boolean isDirectManager = callerEmpId != null && callerEmpId.equals(owner.managerId());
    return isDirectManager || caller.reaches(companyId, owner.unitId(), owner.accountId());
  }

  private static String leaveDescription(ApprovedRequest req) {
    return req.kind() != null && !req.kind().isBlank() ? req.kind() : null;
  }

  private void appendHolidays(
      List<CalendarOccurrenceResponse> out, UUID companyId, LocalDate from, LocalDate to) {
    for (HolidayItem h : attendance.holidays(companyId, from, to)) {
      out.add(
          allDay(
              new AllDaySpec("holiday:" + h.id(), h.id(), EventSourceType.HOLIDAY, h.name(), null),
              h.date(),
              h.date()));
    }
  }

  private void appendBirthdays(
      List<CalendarOccurrenceResponse> out, UUID companyId, LocalDate from, LocalDate to) {
    for (BirthdayItem b : employees.activeBirthdays(companyId)) {
      for (LocalDate date : BirthdayMatcher.matchingDates(b.month(), b.day(), from, to)) {
        out.add(
            allDay(
                new AllDaySpec(
                    "birthday:" + b.employeeId() + ":" + date,
                    b.employeeId(),
                    EventSourceType.BIRTHDAY,
                    "Sinh nhật " + b.fullName(),
                    null),
                date,
                date));
      }
    }
  }

  private void appendContracts(
      List<CalendarOccurrenceResponse> out,
      UUID companyId,
      CallerAccess caller,
      LocalDate from,
      LocalDate to) {
    for (ExpiringContractItem c : employees.contractsEndingBetween(companyId, from, to)) {
      if (!caller.reaches(companyId, c.unitId(), c.accountId())) {
        continue;
      }
      out.add(
          allDay(
              new AllDaySpec(
                  "contract:" + c.contractId(),
                  c.contractId(),
                  EventSourceType.CONTRACT_EXPIRY,
                  "Hết hạn hợp đồng — " + c.employeeName(),
                  "Số HĐ: " + c.number() + " (" + c.employeeCode() + ")"),
              c.endDate(),
              c.endDate()));
    }
  }

  private void appendDocuments(
      List<CalendarOccurrenceResponse> out,
      UUID companyId,
      CallerAccess caller,
      LocalDate from,
      LocalDate to) {
    boolean canSensitive = caller.canViewSensitive(companyId);
    for (ExpiringDocumentItem d : documents.documentsExpiringBetween(companyId, from, to)) {
      if (!caller.reaches(companyId, d.unitId(), d.accountId())) {
        continue;
      }
      String docLabel =
          !d.sensitive() || canSensitive ? d.documentName() : "Đã ẩn (dữ liệu nhạy cảm)";
      out.add(
          allDay(
              new AllDaySpec(
                  "document:" + d.documentId(),
                  d.documentId(),
                  EventSourceType.DOCUMENT_EXPIRY,
                  "Hết hạn giấy tờ — " + d.employeeName(),
                  d.docTypeName() + ": " + docLabel),
              d.expiresAt(),
              d.expiresAt()));
    }
  }

  private record AllDaySpec(
      String key, UUID referenceId, EventSourceType sourceType, String title, String description) {}

  private static CalendarOccurrenceResponse allDay(
      AllDaySpec spec, LocalDate fromDate, LocalDate toDate) {
    Instant startAt = fromDate.atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant();
    Instant endAt =
        toDate.plusDays(1).atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant().minusNanos(1);
    return new CalendarOccurrenceResponse(
        spec.key(),
        null,
        spec.referenceId(),
        spec.sourceType(),
        spec.title(),
        spec.description(),
        null,
        startAt,
        endAt,
        true,
        RecurrenceRule.NONE,
        null,
        false);
  }
}
