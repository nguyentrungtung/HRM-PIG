package vn.hrmpig.organization;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** What other modules may ask the organization module. */
public interface OrganizationFacade {

  /** The group of this installation (TASK-013 Q1: one group, many companies). */
  UUID groupId();

  /** Ids of the companies the caller may see. */
  List<UUID> companyIds();

  /** True when the company exists and the caller may see it. */
  boolean companyVisible(UUID companyId);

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
}
