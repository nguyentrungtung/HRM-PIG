package vn.hrmpig.shared.tenant;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Which data the current caller may see (ADR-0003): one group and either some of its companies or
 * all of them. {@link #none()} sees nothing — the fail-closed default.
 *
 * @param groupId the group, or {@code null} when nothing is visible
 * @param companyIds companies visible when {@code allCompanies} is false
 * @param allCompanies every company of the group is visible (system administrator)
 */
public record TenantContext(UUID groupId, Set<UUID> companyIds, boolean allCompanies) {

  private static final TenantContext NONE = new TenantContext(null, Set.of(), false);

  /** Copies the company set so the context is immutable. */
  public TenantContext {
    companyIds = companyIds == null ? Set.of() : Set.copyOf(companyIds);
  }

  /** Sees nothing. */
  public static TenantContext none() {
    return NONE;
  }

  /** Sees every company of the group. */
  public static TenantContext wholeGroup(UUID groupId) {
    return new TenantContext(groupId, Set.of(), true);
  }

  /** Sees only the given companies of the group. */
  public static TenantContext companies(UUID groupId, Set<UUID> companyIds) {
    return new TenantContext(groupId, companyIds, false);
  }

  /** True when rows of this company may be read or written. */
  public boolean canSee(UUID companyId) {
    return groupId != null && companyId != null && (allCompanies || companyIds.contains(companyId));
  }

  /** Visible company ids joined by commas, the format of {@code app.company_ids}. */
  public String companyIdsCsv() {
    return companyIds.stream().map(UUID::toString).sorted().collect(Collectors.joining(","));
  }
}
