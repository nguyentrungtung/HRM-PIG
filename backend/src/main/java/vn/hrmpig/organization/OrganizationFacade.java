package vn.hrmpig.organization;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** What other modules may ask the organization module. */
public interface OrganizationFacade {

  /** The group of this installation (TASK-013 Q1: one group, many companies). */
  UUID groupId();

  /** Ids of the companies the caller may see. */
  List<UUID> companyIds();

  /** Summaries of the companies the caller may see, ordered by name (TASK-025). */
  List<CompanySummary> companies();

  /** Units of a visible company ordered by name (TASK-025). */
  List<UnitSummary> units(UUID companyId);

  /** True when the company exists and the caller may see it. */
  boolean companyVisible(UUID companyId);

  /**
   * Units of a visible company by lower-case unit code (TASK-021 import resolves "Mã đơn vị").
   *
   * @param companyId the company
   * @return lower-case code to unit id; empty for unknown or invisible companies
   */
  Map<String, UUID> unitIdsByCode(UUID companyId);

  /**
   * Names of visible units (TASK-018 work history); unknown or invisible ids are left out.
   *
   * @param unitIds the units
   * @return unit id to name
   */
  Map<UUID, String> unitNames(Collection<UUID> unitIds);

  /**
   * Names of visible companies (TASK-042 directory); unknown or invisible ids are left out.
   *
   * @param companyIds the companies
   * @return company id to name
   */
  Map<UUID, String> companyNames(Collection<UUID> companyIds);

  /**
   * Ids of visible units whose name matches {@code q} (case- and accent-insensitive, TASK-042).
   *
   * @param q search query
   * @return matching unit ids
   */
  Set<UUID> unitIdsMatchingName(String q);

  /** Company of a visible unit; empty for unknown or invisible units. */
  Optional<UUID> unitCompanyId(UUID unitId);

  /** Employee code prefix of a visible company (BR-04); empty for unknown or invisible ones. */
  Optional<String> employeeCodePrefix(UUID companyId);

  /** The unit and all its sub-units (data scope "unit", BR-02); empty when invisible. */
  Set<UUID> unitSubtree(UUID unitId);

  /**
   * The unit, its parent, … up to the top-level unit, each with its head (TASK-026); empty when the
   * unit is unknown or invisible.
   */
  List<UnitLink> unitAncestry(UUID unitId);

  /** Weekly days off (ISO 1=Monday..7=Sunday) of a visible company (BR-15, TASK-032). */
  Optional<List<Integer>> weeklyDaysOff(UUID companyId);

  /** Replaces the weekly days off of a visible company (1..7 distinct values in 1..7, TASK-032). */
  List<Integer> updateWeeklyDaysOff(UUID companyId, List<Integer> daysOff);

  /** Acquires a row lock on a visible company to serialize schedule mutations (TASK-032). */
  boolean lockCompany(UUID companyId);

  /** Approval reminder delay in hours (1..168) of a visible company (BR-19, TASK-030). */
  Optional<Integer> approvalReminderHours(UUID companyId);

  /** Approval reminder delay in hours by visible company id (TASK-030). */
  Map<UUID, Integer> approvalReminderHoursByCompany();

  /** Updates the approval reminder delay (1..168 hours) of a visible company (TASK-030). */
  int updateApprovalReminderHours(UUID companyId, int hours);
}
