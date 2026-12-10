package vn.hrmpig.identity.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.identity.internal.entity.RoleScope;

class DataScopesTest {

  private static final UUID COMPANY_A = UUID.randomUUID();
  private static final UUID COMPANY_B = UUID.randomUUID();
  private static final UUID SALES = UUID.randomUUID();
  private static final UUID SALES_NORTH = UUID.randomUUID();

  @Test
  void unionOfAssignmentsWidensScope() {
    DataScope scope =
        DataScopes.union(
            List.of(
                new DataScopes.Grant(COMPANY_A, RoleScope.UNIT, Set.of(SALES, SALES_NORTH)),
                new DataScopes.Grant(COMPANY_A, RoleScope.SELF, Set.of()),
                new DataScopes.Grant(COMPANY_B, RoleScope.COMPANY, Set.of())));

    assertThat(scope.wholeGroup()).isFalse();
    assertThat(scope.companyIds()).containsExactlyInAnyOrder(COMPANY_A, COMPANY_B);
    DataScope.CompanyReach first = scope.companies().get(COMPANY_A);
    assertThat(first.wholeCompany()).isFalse();
    assertThat(first.unitIds()).containsExactlyInAnyOrder(SALES, SALES_NORTH);
    assertThat(first.self()).isTrue();
    assertThat(scope.companies().get(COMPANY_B).wholeCompany()).isTrue();
  }

  @Test
  void groupScopeReachesEveryCompanyAndNoRoleReachesNothing() {
    assertThat(
            DataScopes.union(List.of(new DataScopes.Grant(COMPANY_A, RoleScope.GROUP, Set.of())))
                .wholeGroup())
        .isTrue();
    DataScope none = DataScopes.union(List.of());
    assertThat(none.wholeGroup()).isFalse();
    assertThat(none.companyIds()).isEmpty();
  }
}
