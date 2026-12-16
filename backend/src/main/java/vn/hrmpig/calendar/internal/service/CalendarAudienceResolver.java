package vn.hrmpig.calendar.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.calendar.internal.dto.AttendeeLabel;
import vn.hrmpig.calendar.internal.entity.AttendeeTargetType;
import vn.hrmpig.calendar.internal.entity.CalendarAttendee;
import vn.hrmpig.calendar.internal.entity.CalendarAudienceType;
import vn.hrmpig.calendar.internal.entity.CalendarEvent;
import vn.hrmpig.calendar.internal.entity.CalendarEventScope;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeLabel;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;

/** Resolves visibility, display labels, and reminder recipients for calendar events (BR-36). */
@Component
class CalendarAudienceResolver {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final Clock clock;

  CalendarAudienceResolver(OrganizationFacade organization, EmployeeFacade employees, Clock clock) {
    this.organization = organization;
    this.employees = employees;
    this.clock = clock;
  }

  boolean canViewEvent(
      CalendarEvent event,
      List<CalendarAttendee> eventAttendees,
      CallerAccess caller,
      boolean canManageCompany,
      Optional<EmployeeProfile> callerProfile) {
    if (event.getScope() == CalendarEventScope.PERSONAL) {
      return event.getOwnerAccountId().equals(caller.accountId());
    }
    if (canManageCompany || event.getAudienceType() == CalendarAudienceType.COMPANY) {
      return true;
    }
    return callerProfile
        .filter(p -> p.companyId().equals(event.getCompanyId()))
        .map(p -> matchesAttendee(p, eventAttendees, new HashMap<>()))
        .orElse(false);
  }

  boolean matchesAttendee(
      EmployeeProfile profile,
      List<CalendarAttendee> eventAttendees,
      Map<UUID, Set<UUID>> subtreeCache) {
    for (CalendarAttendee attendee : eventAttendees) {
      if (attendee.getTargetType() == AttendeeTargetType.EMPLOYEE
          && attendee.getTargetId().equals(profile.id())) {
        return true;
      }
      if (attendee.getTargetType() == AttendeeTargetType.UNIT) {
        Set<UUID> subtree =
            subtreeCache.computeIfAbsent(attendee.getTargetId(), organization::unitSubtree);
        if (profile.unitId() != null && subtree.contains(profile.unitId())) {
          return true;
        }
      }
    }
    return false;
  }

  Labels loadLabels(List<CalendarAttendee> rows) {
    List<UUID> unitIds = extractIds(rows, AttendeeTargetType.UNIT);
    List<UUID> empIds = extractIds(rows, AttendeeTargetType.EMPLOYEE);
    Map<UUID, String> unitNames = unitIds.isEmpty() ? Map.of() : organization.unitNames(unitIds);
    Map<UUID, EmployeeLabel> empLabels =
        empIds.isEmpty() ? Map.of() : employees.employeeLabels(empIds);
    return new Labels(toLabels(unitIds, unitNames), toEmployeeLabels(empIds, empLabels));
  }

  Set<UUID> resolveRecipientAccountIds(CalendarEvent event, List<CalendarAttendee> eventAttendees) {
    if (event.getScope() == CalendarEventScope.PERSONAL) {
      return Set.of(event.getOwnerAccountId());
    }
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    List<EmployeeSummary> active = employees.activeEmployees(event.getCompanyId());
    if (event.getAudienceType() == CalendarAudienceType.COMPANY) {
      Set<UUID> all = new LinkedHashSet<>();
      for (EmployeeSummary e : active) {
        if (isActiveAccount(e, today)) {
          all.add(e.accountId());
        }
      }
      return all;
    }
    return resolveTargetedRecipients(active, eventAttendees, today);
  }

  private Set<UUID> resolveTargetedRecipients(
      List<EmployeeSummary> active, List<CalendarAttendee> eventAttendees, LocalDate today) {
    Set<UUID> allowedUnits = new LinkedHashSet<>();
    Set<UUID> allowedEmployees = new LinkedHashSet<>();
    for (CalendarAttendee attendee : eventAttendees) {
      if (attendee.getTargetType() == AttendeeTargetType.UNIT) {
        allowedUnits.addAll(organization.unitSubtree(attendee.getTargetId()));
      } else {
        allowedEmployees.add(attendee.getTargetId());
      }
    }
    Set<UUID> accounts = new LinkedHashSet<>();
    for (EmployeeSummary e : active) {
      if (isActiveAccount(e, today) && matchesTarget(e, allowedEmployees, allowedUnits)) {
        accounts.add(e.accountId());
      }
    }
    return accounts;
  }

  private static boolean matchesTarget(
      EmployeeSummary e, Set<UUID> allowedEmployees, Set<UUID> allowedUnits) {
    return allowedEmployees.contains(e.id())
        || (e.unitId() != null && allowedUnits.contains(e.unitId()));
  }

  private static List<UUID> extractIds(List<CalendarAttendee> rows, AttendeeTargetType type) {
    return rows.stream()
        .filter(a -> a.getTargetType() == type)
        .map(CalendarAttendee::getTargetId)
        .distinct()
        .toList();
  }

  private static List<AttendeeLabel> toLabels(List<UUID> ids, Map<UUID, String> names) {
    return ids.stream().map(id -> new AttendeeLabel(id, names.getOrDefault(id, ""))).toList();
  }

  private static List<AttendeeLabel> toEmployeeLabels(
      List<UUID> ids, Map<UUID, EmployeeLabel> labels) {
    return ids.stream()
        .map(id -> {
          EmployeeLabel label = labels.get(id);
          return new AttendeeLabel(id, label == null ? "" : label.fullName());
        })
        .toList();
  }

  private static boolean isActiveAccount(EmployeeSummary e, LocalDate today) {
    return e.accountId() != null
        && e.working()
        && (e.leavingOn() == null || !e.leavingOn().isBefore(today));
  }

  record Labels(List<AttendeeLabel> units, List<AttendeeLabel> employees) {}
}
