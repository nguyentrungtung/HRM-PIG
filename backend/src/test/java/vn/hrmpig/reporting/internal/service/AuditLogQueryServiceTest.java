package vn.hrmpig.reporting.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.audit.AuditLogRecord;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.organization.CompanySummary;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.reporting.internal.dto.AuditLogQuery;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.tenant.CurrentTenant;

/** Unit tests for audit log date-range validation, timezone bounds and export row cap (US-51). */
class AuditLogQueryServiceTest {

  @Test
  void validatesDateRangeAndExportRowCap() {
    AuditFacade audit = mock(AuditFacade.class);
    OrganizationFacade org = mock(OrganizationFacade.class);
    EmployeeFacade emp = mock(EmployeeFacade.class);
    CurrentAccess access = mock(CurrentAccess.class);
    CurrentTenant tenant = new CurrentTenant(List.of());
    PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
    when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    when(org.groupId()).thenReturn(UUID.randomUUID());
    when(org.companies())
        .thenReturn(List.of(new CompanySummary(UUID.randomUUID(), "C1", "C1", "ACTIVE")));
    when(access.get())
        .thenReturn(
            java.util.Optional.of(
                new CallerAccess(
                    UUID.randomUUID(),
                    "admin@example.test",
                    true,
                    Map.of(),
                    Set.of(),
                    new DataScope(true, Map.of()))));

    ReportingGuard guard = new ReportingGuard(access, org);
    AuditLogQueryService service = new AuditLogQueryService(audit, org, emp, guard, tenant, tx);

    // 1. from > to -> 422 REPORTING_INVALID_DATE_RANGE
    AuditLogQuery reversed =
        new AuditLogQuery(
            null,
            null,
            false,
            null,
            null,
            null,
            null,
            LocalDate.of(2027, 4, 2),
            LocalDate.of(2027, 4, 1));
    assertThatThrownBy(() -> service.search(reversed, 0, 20))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ReportingErrorCode.INVALID_DATE_RANGE);

    // 2. > 12 months -> 422 REPORTING_DATE_RANGE_TOO_WIDE
    AuditLogQuery tooWide =
        new AuditLogQuery(
            null,
            null,
            false,
            null,
            null,
            null,
            null,
            LocalDate.of(2025, 1, 1),
            LocalDate.of(2026, 1, 2));
    assertThatThrownBy(() -> service.search(tooWide, 0, 20))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ReportingErrorCode.DATE_RANGE_TOO_WIDE);

    // 3. Exactly 10,001 rows returned -> 422 REPORTING_EXPORT_TOO_LARGE
    AuditLogRecord sample =
        new AuditLogRecord(
            UUID.randomUUID(),
            null,
            null,
            "system",
            AuditAction.VIEW,
            "AUDIT_LOG",
            UUID.randomUUID(),
            List.of("from"),
            Instant.parse("2027-03-04T19:00:00Z"),
            null);
    when(audit.listForExport(any(), anyInt()))
        .thenReturn(Collections.nCopies(AuditLogQueryService.MAX_EXPORT_ROWS + 1, sample));

    AuditLogQuery valid =
        new AuditLogQuery(
            null,
            null,
            false,
            null,
            null,
            null,
            null,
            LocalDate.of(2025, 1, 1),
            LocalDate.of(2026, 1, 1));
    assertThatThrownBy(() -> service.export(valid))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ReportingErrorCode.EXPORT_TOO_LARGE);

    assertThat(AuditFieldLabels.labels(List.of("NATIONAL_ID", "bankAccount")))
        .containsExactly("CCCD", "Số tài khoản");
  }
}
