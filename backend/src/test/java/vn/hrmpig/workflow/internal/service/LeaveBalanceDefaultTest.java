package vn.hrmpig.workflow.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.workflow.internal.entity.LeaveBalance;
import vn.hrmpig.workflow.internal.repository.LeaveBalanceRepository;

/** Unit tests for {@link DefaultLeaveBalance}. */
class LeaveBalanceDefaultTest {

  @Test
  void defaultsToTwelveDays() {
    LeaveBalanceRepository repo = mock(LeaveBalanceRepository.class);
    DefaultLeaveBalance service = new DefaultLeaveBalance(repo);
    UUID groupId = UUID.randomUUID();
    UUID companyId = UUID.randomUUID();
    UUID employeeId = UUID.randomUUID();

    when(repo.findByEmployeeIdAndYear(employeeId, 2026)).thenReturn(Optional.empty());
    assertThat(service.remaining(companyId, employeeId, 2026))
        .isEqualByComparingTo(new BigDecimal("12.0"));

    LeaveBalance created =
        new LeaveBalance(groupId, companyId, employeeId, 2026, new BigDecimal("12.0"));
    when(repo.findForUpdateByEmployeeIdAndYear(employeeId, 2026)).thenReturn(Optional.empty());
    when(repo.saveAndFlush(any())).thenReturn(created);

    service.deduct(groupId, companyId, employeeId, 2026, new BigDecimal("2.5"));
    assertThat(created.remaining()).isEqualByComparingTo(new BigDecimal("9.5"));

    when(repo.findByEmployeeIdAndYear(employeeId, 2027)).thenReturn(Optional.empty());
    assertThat(service.remaining(companyId, employeeId, 2027))
        .isEqualByComparingTo(new BigDecimal("12.0"));
  }
}
