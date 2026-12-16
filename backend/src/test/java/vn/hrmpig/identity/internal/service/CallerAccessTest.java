package vn.hrmpig.identity.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.internal.entity.RolePermission;
import vn.hrmpig.identity.internal.entity.RoleTemplate;

/** Verifies group-scoped authorities and AUDIT_LOGS template assignment (BR-42, TASK-025). */
class CallerAccessTest {

  @Test
  void checksGroupAuthorityDistinctFromCompanyAuthority() {
    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    CallerAccess groupAuditor =
        new CallerAccess(
            UUID.randomUUID(),
            "auditor@example.test",
            false,
            Map.of(companyA, Set.of("AUDIT_LOGS:VIEW")),
            Set.of("AUDIT_LOGS:VIEW"),
            new DataScope(true, Map.of()));

    assertThat(groupAuditor.can(companyA, Feature.AUDIT_LOGS, Action.VIEW)).isTrue();
    assertThat(groupAuditor.can(companyB, Feature.AUDIT_LOGS, Action.VIEW)).isFalse();
    assertThat(groupAuditor.hasGroupAuthority(Feature.AUDIT_LOGS, Action.VIEW)).isTrue();
    assertThat(groupAuditor.hasGroupAuthority(Feature.REPORTS, Action.VIEW)).isFalse();

    CallerAccess companyAdmin =
        new CallerAccess(
            UUID.randomUUID(),
            "admin.a@example.test",
            false,
            Map.of(companyA, Set.of("AUDIT_LOGS:VIEW", "REPORTS:VIEW")),
            Set.of(),
            new DataScope(
                false, Map.of(companyA, new DataScope.CompanyReach(true, Set.of(), false))));

    assertThat(companyAdmin.hasGroupAuthority(Feature.AUDIT_LOGS, Action.VIEW)).isFalse();
    assertThat(companyAdmin.hasGroupAuthority(Feature.REPORTS, Action.VIEW)).isFalse();
  }

  @Test
  void onlyAdminTemplateGetsAuditLogsPermission() {
    assertThat(RoleTemplate.ADMIN.permissions())
        .contains(new RolePermission(Feature.AUDIT_LOGS, Action.VIEW));
    assertThat(RoleTemplate.HR.permissions())
        .doesNotContain(new RolePermission(Feature.AUDIT_LOGS, Action.VIEW));
    assertThat(RoleTemplate.MANAGER.permissions())
        .doesNotContain(new RolePermission(Feature.AUDIT_LOGS, Action.VIEW));
    assertThat(RoleTemplate.EMPLOYEE.permissions())
        .doesNotContain(new RolePermission(Feature.AUDIT_LOGS, Action.VIEW));
  }
}
