package vn.hrmpig.shared.tenant;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * First layer of ADR-0003: Hibernate filters, switched on for every session ({@code autoEnabled}),
 * whose parameters come from {@link CurrentTenant}. Declared on {@link GroupScopedEntity}.
 */
public final class TenantFilters {

  /** Rows of the caller's group only. */
  public static final String GROUP = "tenantGroup";

  /** Rows of the caller's companies only. */
  public static final String COMPANY = "tenantCompany";

  /** Matches nothing: used instead of a {@code null} group. */
  static final UUID NO_GROUP = new UUID(0L, 0L);

  private TenantFilters() {}

  /** Supplies {@code :groupId}. */
  public static final class GroupIdParam implements Supplier<UUID> {
    private final CurrentTenant currentTenant;

    /** Created by Hibernate through the Spring bean container. */
    public GroupIdParam(CurrentTenant currentTenant) {
      this.currentTenant = currentTenant;
    }

    @Override
    public UUID get() {
      UUID groupId = currentTenant.get().groupId();
      return groupId == null ? NO_GROUP : groupId;
    }
  }

  /** Supplies {@code :allCompanies}. */
  public static final class AllCompaniesParam implements Supplier<Boolean> {
    private final CurrentTenant currentTenant;

    /** Created by Hibernate through the Spring bean container. */
    public AllCompaniesParam(CurrentTenant currentTenant) {
      this.currentTenant = currentTenant;
    }

    @Override
    public Boolean get() {
      return currentTenant.get().allCompanies();
    }
  }

  /** Supplies {@code :companyIds} as comma-separated text (read by {@code app_uuid_list}). */
  public static final class CompanyIdsParam implements Supplier<String> {
    private final CurrentTenant currentTenant;

    /** Created by Hibernate through the Spring bean container. */
    public CompanyIdsParam(CurrentTenant currentTenant) {
      this.currentTenant = currentTenant;
    }

    @Override
    public String get() {
      return currentTenant.get().companyIdsCsv();
    }
  }
}
