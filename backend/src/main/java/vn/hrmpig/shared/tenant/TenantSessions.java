package vn.hrmpig.shared.tenant;

import jakarta.persistence.EntityManager;
import org.hibernate.Session;

/**
 * Binds Hibernate tenant filters and PostgreSQL RLS session variables to an already open
 * transaction without borrowing a second connection (needed inside
 * {@code @ApplicationModuleListener} async handlers under a small pool).
 */
public final class TenantSessions {

  private TenantSessions() {}

  /** Applies {@code context} to {@code entityManager}'s Hibernate session and JDBC connection. */
  public static void apply(EntityManager entityManager, TenantContext context) {
    Session session = entityManager.unwrap(Session.class);
    session
        .enableFilter(TenantFilters.GROUP)
        .setParameter(
            "groupId", context.groupId() == null ? TenantFilters.NO_GROUP : context.groupId());
    session
        .enableFilter(TenantFilters.COMPANY)
        .setParameter("allCompanies", context.allCompanies())
        .setParameter("companyIds", context.companyIdsCsv());
    entityManager
        .createNativeQuery(
            "select set_config('app.group_id', :groupId, true),"
                + " set_config('app.company_ids', :companyIds, true),"
                + " set_config('app.all_companies', :allCompanies, true)")
        .setParameter("groupId", context.groupId() == null ? "" : context.groupId().toString())
        .setParameter("companyIds", context.companyIdsCsv())
        .setParameter("allCompanies", Boolean.toString(context.allCompanies()))
        .getSingleResult();
  }
}
