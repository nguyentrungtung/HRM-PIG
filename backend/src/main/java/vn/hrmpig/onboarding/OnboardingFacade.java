package vn.hrmpig.onboarding;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public queries of the onboarding module for other modules. */
public interface OnboardingFacade {

  /**
   * Returns all non-cancelled checklists of {@code employeeId}, newest first.
   *
   * @param employeeId employee id
   * @return checklist summaries
   */
  List<ChecklistSummary> listForEmployee(UUID employeeId);

  /**
   * Returns the active (open or closed) offboarding checklist of {@code employeeId}, if any.
   *
   * @param employeeId employee id
   * @return offboarding checklist summary
   */
  Optional<ChecklistSummary> offboardingForEmployee(UUID employeeId);

  /**
   * Summary of an onboarding/offboarding checklist.
   *
   * @param id checklist id
   * @param kind ONBOARDING or OFFBOARDING
   * @param status OPEN, CLOSED, or CANCELLED
   * @param totalItems total number of items
   * @param resolvedItems number of DONE or SKIPPED items
   */
  record ChecklistSummary(
      UUID id, ChecklistKind kind, ChecklistStatus status, int totalItems, int resolvedItems) {}
}
