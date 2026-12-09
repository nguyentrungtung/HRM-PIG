package vn.hrmpig.shared.tenant;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.util.UUID;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import vn.hrmpig.shared.BaseEntity;

/** A row that belongs to one group (ADR-0003); only the caller's group is ever loaded. */
@MappedSuperclass
@FilterDef(
    name = TenantFilters.GROUP,
    defaultCondition = "group_id = :groupId",
    autoEnabled = true,
    applyToLoadByKey = true,
    parameters =
        @ParamDef(name = "groupId", type = UUID.class, resolver = TenantFilters.GroupIdParam.class))
@FilterDef(
    name = TenantFilters.COMPANY,
    defaultCondition = "(:allCompanies or company_id = any(app_uuid_list(:companyIds)))",
    autoEnabled = true,
    applyToLoadByKey = true,
    parameters = {
      @ParamDef(
          name = "allCompanies",
          type = Boolean.class,
          resolver = TenantFilters.AllCompaniesParam.class),
      @ParamDef(
          name = "companyIds",
          type = String.class,
          resolver = TenantFilters.CompanyIdsParam.class)
    })
@Filter(name = TenantFilters.GROUP)
public abstract class GroupScopedEntity extends BaseEntity {

  @Column(name = "group_id", nullable = false, updatable = false)
  private UUID groupId;

  /** For JPA only. */
  protected GroupScopedEntity() {}

  /** Creates a row of {@code groupId}. */
  protected GroupScopedEntity(UUID groupId) {
    this.groupId = groupId;
  }

  public UUID getGroupId() {
    return groupId;
  }
}
