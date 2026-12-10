package vn.hrmpig.identity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The data the caller's roles reach (BR-02), the union of all their assignments. Business modules
 * filter their rows with it (TASK-017: employees); company visibility itself is enforced by the
 * tenant context and RLS.
 *
 * @param wholeGroup a GROUP-scoped role: every company, everything in it
 * @param companies reach inside each company the caller may see
 */
public record DataScope(boolean wholeGroup, Map<UUID, CompanyReach> companies) {

  private static final DataScope NONE = new DataScope(false, Map.of());

  /** Copies the map so the scope cannot change after it is built. */
  public DataScope {
    companies = new HashMap<>(companies);
  }

  /** Reaches nothing. */
  public static DataScope none() {
    return NONE;
  }

  /** Companies with any reach. */
  public Set<UUID> companyIds() {
    return Set.copyOf(companies.keySet());
  }

  /**
   * Reach inside one company: the whole company, some units (each with its sub-units), and/or the
   * caller's own records.
   *
   * @param wholeCompany a COMPANY-scoped role of this company
   * @param unitIds units reached through UNIT-scoped roles, sub-units included
   * @param self a SELF-scoped role: the caller's own records
   */
  public record CompanyReach(boolean wholeCompany, Set<UUID> unitIds, boolean self) {

    /** Copies the units so the reach cannot change after it is built. */
    public CompanyReach {
      unitIds = new HashSet<>(unitIds);
    }
  }
}
