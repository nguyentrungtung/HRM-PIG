package vn.hrmpig.calendar.internal.service;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.calendar.internal.dto.CalendarEventRequest;
import vn.hrmpig.calendar.internal.entity.CalendarAudienceType;
import vn.hrmpig.calendar.internal.entity.CalendarEventScope;
import vn.hrmpig.calendar.internal.entity.RecurrenceRule;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Validates schedule boundaries and target audiences for calendar events. */
@Component
class CalendarAudienceValidator {

  private final OrganizationFacade organization;
  private final EmployeeFacade employees;

  CalendarAudienceValidator(OrganizationFacade organization, EmployeeFacade employees) {
    this.organization = organization;
    this.employees = employees;
  }

  void validateSchedule(CalendarEventRequest request) {
    if (request.endAt().isBefore(request.startAt())) {
      throw new BusinessException(
          CalendarErrorCode.INVALID_TIME_RANGE, "endAt must not be before startAt");
    }
    validateRecurrence(request);
  }

  ResolvedAudience validateAudience(UUID companyId, CalendarEventRequest request) {
    List<UUID> unitIds = distinctNonNull(request.unitIds());
    List<UUID> empIds = distinctNonNull(request.employeeIds());
    if (request.scope() == CalendarEventScope.PERSONAL) {
      return validatePersonal(request.audienceType(), unitIds, empIds);
    }
    return validateCompany(companyId, request.audienceType(), unitIds, empIds);
  }

  private static void validateRecurrence(CalendarEventRequest request) {
    if (request.recurrenceUntil() == null) {
      return;
    }
    if (request.recurrenceRule() == null || request.recurrenceRule() == RecurrenceRule.NONE) {
      throw new BusinessException(
          CalendarErrorCode.INVALID_RECURRENCE, "recurrenceUntil requires a recurring event rule");
    }
    LocalDate startDate =
        ZonedDateTime.ofInstant(request.startAt(), RecurrenceExpander.VN_ZONE).toLocalDate();
    if (request.recurrenceUntil().isBefore(startDate)) {
      throw new BusinessException(
          CalendarErrorCode.INVALID_RECURRENCE, "recurrenceUntil must be on or after startAt");
    }
  }

  private static ResolvedAudience validatePersonal(
      CalendarAudienceType type, List<UUID> unitIds, List<UUID> empIds) {
    boolean invalidAudience = type != null && type != CalendarAudienceType.SELF;
    if (!unitIds.isEmpty() || !empIds.isEmpty() || invalidAudience) {
      throw new BusinessException(
          CalendarErrorCode.INVALID_AUDIENCE, "Personal events cannot invite other attendees");
    }
    return new ResolvedAudience(CalendarAudienceType.SELF, List.of(), List.of());
  }

  private ResolvedAudience validateCompany(
      UUID companyId, CalendarAudienceType requestedType, List<UUID> unitIds, List<UUID> empIds) {
    CalendarAudienceType type =
        requestedType == null ? CalendarAudienceType.COMPANY : requestedType;
    if (type == CalendarAudienceType.SELF) {
      throw new BusinessException(
          CalendarErrorCode.INVALID_AUDIENCE, "Company events cannot use SELF audience");
    }
    if (type == CalendarAudienceType.COMPANY) {
      return validateCompanyWide(unitIds, empIds);
    }
    return validateTargetedCompany(companyId, unitIds, empIds);
  }

  private static ResolvedAudience validateCompanyWide(List<UUID> unitIds, List<UUID> empIds) {
    if (!unitIds.isEmpty() || !empIds.isEmpty()) {
      throw new BusinessException(
          CalendarErrorCode.INVALID_AUDIENCE,
          "Company-wide events cannot also specify targeted invitees");
    }
    return new ResolvedAudience(CalendarAudienceType.COMPANY, List.of(), List.of());
  }

  private ResolvedAudience validateTargetedCompany(
      UUID companyId, List<UUID> unitIds, List<UUID> empIds) {
    if (unitIds.isEmpty() && empIds.isEmpty()) {
      throw new BusinessException(
          CalendarErrorCode.INVALID_AUDIENCE, "Targeted event requires at least one invitee");
    }
    checkUnits(companyId, unitIds);
    checkEmployees(companyId, empIds);
    return new ResolvedAudience(CalendarAudienceType.TARGETED, unitIds, empIds);
  }

  private void checkUnits(UUID companyId, List<UUID> unitIds) {
    for (UUID unitId : unitIds) {
      if (!organization.unitCompanyId(unitId).map(companyId::equals).orElse(false)) {
        throw new BusinessException(
            CalendarErrorCode.INVALID_AUDIENCE, "Invited unit does not belong to company");
      }
    }
  }

  private void checkEmployees(UUID companyId, List<UUID> empIds) {
    for (UUID empId : empIds) {
      if (!isActiveCompanyEmployee(companyId, empId)) {
        throw new BusinessException(
            CalendarErrorCode.INVALID_AUDIENCE, "Invited employee is inactive or not in company");
      }
    }
  }

  private boolean isActiveCompanyEmployee(UUID companyId, UUID empId) {
    return employees
        .profile(empId)
        .filter(p -> p.companyId().equals(companyId))
        .filter(p -> p.working())
        .isPresent();
  }

  private static List<UUID> distinctNonNull(Collection<UUID> ids) {
    if (ids == null || ids.isEmpty()) {
      return List.of();
    }
    return ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
  }

  record ResolvedAudience(
      CalendarAudienceType audienceType, List<UUID> unitIds, List<UUID> employeeIds) {}
}
