package vn.hrmpig.reporting.internal.service;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.tenant.TenantContext;

/** Resolves caller permissions, tenant contexts and data scopes for reporting endpoints. */
@Component
class ReportingGuard {

  private final CurrentAccess currentAccess;
  private final OrganizationFacade organization;

  ReportingGuard(CurrentAccess currentAccess, OrganizationFacade organization) {
    this.currentAccess = currentAccess;
    this.organization = organization;
  }

  CallerAccess caller() {
    return currentAccess
        .get()
        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHENTICATED));
  }

  AuditScope requireAuditScope(UUID requestedCompanyId) {
    CallerAccess caller = caller();
    UUID groupId = organization.groupId();
    if (caller.hasGroupAuthority(Feature.AUDIT_LOGS, Action.VIEW)) {
      TenantContext wholeGroup = requireGroupTenant(groupId, requestedCompanyId);
      return new AuditScope(caller, wholeGroup, requestedCompanyId, requestedCompanyId);
    }
    CompanySelection selection = selectCompanies(caller, Feature.AUDIT_LOGS, requestedCompanyId);
    return new AuditScope(
        caller,
        TenantContext.companies(groupId, selection.scoped()),
        requestedCompanyId,
        selection.auditCompanyId());
  }

  HeadcountScope requireHeadcountScope(UUID requestedCompanyId) {
    CallerAccess caller = caller();
    UUID groupId = organization.groupId();
    if (caller.hasGroupAuthority(Feature.REPORTS, Action.VIEW)) {
      TenantContext wholeGroup = requireGroupTenant(groupId, requestedCompanyId);
      return new HeadcountScope(
          caller, wholeGroup, true, requestedCompanyId, requestedCompanyId, true);
    }
    CompanySelection selection = selectCompanies(caller, Feature.REPORTS, requestedCompanyId);
    return new HeadcountScope(
        caller,
        TenantContext.companies(groupId, selection.scoped()),
        false,
        requestedCompanyId,
        selection.auditCompanyId(),
        isWholeCompanyEverywhere(caller, selection.scoped()));
  }

  DashboardScope requireDashboardScope(UUID requestedCompanyId, UUID requestedUnitId) {
    CallerAccess caller = caller();
    UUID groupId = organization.groupId();
    if (caller.hasGroupAuthority(Feature.REPORTS, Action.VIEW)) {
      TenantContext wholeGroup = requireGroupTenant(groupId, requestedCompanyId);
      requireCompanyForUnit(requestedUnitId, requestedCompanyId);
      Set<UUID> targetCompanies =
          requestedCompanyId != null
              ? Set.of(requestedCompanyId)
              : Set.copyOf(organization.companyIds());
      return new DashboardScope(
          caller, wholeGroup, true, requestedCompanyId, requestedUnitId, targetCompanies, true);
    }
    CompanySelection selection = selectCompanies(caller, Feature.REPORTS, requestedCompanyId);
    UUID effectiveCompanyId = resolveEffectiveCompany(requestedCompanyId, selection.scoped());
    requireCompanyForUnit(requestedUnitId, effectiveCompanyId);
    return new DashboardScope(
        caller,
        TenantContext.companies(groupId, selection.scoped()),
        false,
        effectiveCompanyId,
        requestedUnitId,
        selection.scoped(),
        isWholeCompanyEverywhere(caller, selection.scoped()));
  }

  private static UUID resolveEffectiveCompany(UUID requestedCompanyId, Set<UUID> scoped) {
    if (requestedCompanyId != null) {
      return requestedCompanyId;
    }
    return scoped.size() == 1 ? scoped.iterator().next() : null;
  }

  private static void requireCompanyForUnit(UUID unitId, UUID effectiveCompanyId) {
    if (unitId != null && effectiveCompanyId == null) {
      throw new BusinessException(
          ReportingErrorCode.UNIT_REQUIRES_COMPANY,
          "Filtering by unit requires a specific company");
    }
  }

  private TenantContext requireGroupTenant(UUID groupId, UUID requestedCompanyId) {
    TenantContext wholeGroup = TenantContext.wholeGroup(groupId);
    if (requestedCompanyId != null && !companyExistsInGroup(requestedCompanyId, wholeGroup)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    return wholeGroup;
  }

  private static CompanySelection selectCompanies(
      CallerAccess caller, Feature feature, UUID requestedCompanyId) {
    Set<UUID> allowed = allowedCompanies(caller, feature);
    if (allowed.isEmpty()) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing " + feature.name() + ":VIEW");
    }
    if (requestedCompanyId != null && !allowed.contains(requestedCompanyId)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Outside your company rights");
    }
    Set<UUID> scoped = requestedCompanyId != null ? Set.of(requestedCompanyId) : allowed;
    UUID auditCompanyId =
        requestedCompanyId != null
            ? requestedCompanyId
            : allowed.stream().min(Comparator.naturalOrder()).orElseThrow();
    return new CompanySelection(scoped, auditCompanyId);
  }

  private boolean companyExistsInGroup(UUID companyId, TenantContext wholeGroup) {
    return organization.companyIds().contains(companyId)
        || wholeGroup.groupId() != null && organization.companyVisible(companyId);
  }

  private static Set<UUID> allowedCompanies(CallerAccess caller, Feature feature) {
    Set<UUID> allowed = new LinkedHashSet<>();
    for (UUID cid : caller.companyAuthorities().keySet()) {
      if (caller.can(cid, feature, Action.VIEW)) {
        allowed.add(cid);
      }
    }
    return Set.copyOf(allowed);
  }

  private static boolean isWholeCompanyEverywhere(CallerAccess caller, Set<UUID> companies) {
    for (UUID cid : companies) {
      CompanyReach reach = caller.scope().companies().get(cid);
      if (reach == null || !reach.wholeCompany()) {
        return false;
      }
    }
    return true;
  }

  private record CompanySelection(Set<UUID> scoped, UUID auditCompanyId) {}

  record AuditScope(
      CallerAccess caller, TenantContext tenant, UUID filterCompanyId, UUID selfAuditCompanyId) {}

  record HeadcountScope(
      CallerAccess caller,
      TenantContext tenant,
      boolean groupAuthorized,
      UUID filterCompanyId,
      UUID selfAuditCompanyId,
      boolean wholeCompany) {}

  record DashboardScope(
      CallerAccess caller,
      TenantContext tenant,
      boolean groupAuthorized,
      UUID effectiveCompanyId,
      UUID unitId,
      Set<UUID> companyIds,
      boolean wholeCompany) {}
}
