package vn.hrmpig.shared.tenant;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.util.UUID;
import org.hibernate.annotations.Filter;

/**
 * A row that belongs to one company (ADR-0003). Only rows of the caller's companies are loaded;
 * row-level security in PostgreSQL enforces the same rule a second time.
 */
@MappedSuperclass
@Filter(name = TenantFilters.COMPANY)
public abstract class CompanyScopedEntity extends GroupScopedEntity {

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  /** For JPA only. */
  protected CompanyScopedEntity() {}

  /** Creates a row of {@code companyId} in {@code groupId}. */
  protected CompanyScopedEntity(UUID groupId, UUID companyId) {
    super(groupId);
    this.companyId = companyId;
  }

  public UUID getCompanyId() {
    return companyId;
  }
}
