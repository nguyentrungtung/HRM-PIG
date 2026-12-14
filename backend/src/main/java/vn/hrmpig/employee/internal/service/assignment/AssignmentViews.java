package vn.hrmpig.employee.internal.service.assignment;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.internal.dto.AssignmentResponse;
import vn.hrmpig.employee.internal.entity.Assignment;
import vn.hrmpig.organization.OrganizationFacade;

/** Work-history rows as responses: unit names looked up once, status on today. */
@Component
class AssignmentViews {

  private final OrganizationFacade organization;
  private final Clock clock;

  AssignmentViews(OrganizationFacade organization, Clock clock) {
    this.organization = organization;
    this.clock = clock;
  }

  List<AssignmentResponse> of(List<Assignment> rows) {
    LocalDate today = LocalDate.now(clock);
    Map<UUID, String> names =
        organization.unitNames(rows.stream().map(Assignment::getUnitId).distinct().toList());
    return rows.stream().map(a -> map(a, names.get(a.getUnitId()), today)).toList();
  }

  AssignmentResponse of(Assignment row) {
    return of(List.of(row)).getFirst();
  }

  private static AssignmentResponse map(Assignment a, String unitName, LocalDate today) {
    return new AssignmentResponse(
        a.getId(),
        a.getEmployeeId(),
        a.getKind(),
        a.getUnitId(),
        unitName,
        a.getJobTitle(),
        a.getManagerId(),
        a.getStartDate(),
        a.getEndDate(),
        a.status(today),
        a.getVersion());
  }
}
