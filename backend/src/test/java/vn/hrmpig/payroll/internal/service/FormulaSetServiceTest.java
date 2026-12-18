package vn.hrmpig.payroll.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.internal.dto.FormulaItemKind;
import vn.hrmpig.payroll.internal.dto.FormulaItemRequest;
import vn.hrmpig.payroll.internal.dto.FormulaSetResponse;
import vn.hrmpig.payroll.internal.dto.SaveFormulaSetRequest;
import vn.hrmpig.payroll.internal.entity.FormulaSet;
import vn.hrmpig.payroll.internal.repository.FormulaSetRepository;
import vn.hrmpig.payroll.internal.service.formula.FormulaParser;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Unit tests for {@link FormulaSetService} (TC-01, TC-13, TC-14). */
class FormulaSetServiceTest {

  private static final UUID GROUP_ID = UUID.randomUUID();
  private static final UUID COMPANY_ID = UUID.randomUUID();
  private static final UUID ACCOUNT_ID = UUID.randomUUID();

  private FormulaSetRepository repository;
  private OrganizationFacade organization;
  private EmployeeFacade employees;
  private CurrentAccess currentAccess;
  private AuditFacade audit;
  private FormulaSetService service;

  @BeforeEach
  void setUp() {
    repository = mock(FormulaSetRepository.class);
    organization = mock(OrganizationFacade.class);
    employees = mock(EmployeeFacade.class);
    currentAccess = mock(CurrentAccess.class);
    audit = mock(AuditFacade.class);
    PayrollGuard guard = new PayrollGuard(currentAccess);
    service =
        new FormulaSetService(
            repository,
            organization,
            employees,
            guard,
            new FormulaSetValidator(new FormulaParser()),
            audit,
            JsonMapper.builder().build());

    CallerAccess hr =
        new CallerAccess(
            ACCOUNT_ID,
            "hr@example.com",
            false,
            Map.of(COMPANY_ID, Set.of("PAYROLL:VIEW", "PAYROLL:UPDATE")),
            new DataScope(
                false, Map.of(COMPANY_ID, new DataScope.CompanyReach(true, Set.of(), false))));
    when(currentAccess.get()).thenReturn(Optional.of(hr));
    when(organization.groupId()).thenReturn(GROUP_ID);
    when(organization.lockCompany(COMPANY_ID)).thenReturn(true);
    when(employees.profileByAccount(ACCOUNT_ID))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    UUID.randomUUID(),
                    COMPANY_ID,
                    UUID.randomUUID(),
                    "Nguyễn HR",
                    ACCOUNT_ID,
                    null,
                    true)));
  }

  @Test
  void savesNewVersionAndDeactivatesPreviousActive() {
    FormulaSet existing = new FormulaSet(GROUP_ID, COMPANY_ID, 1, "v1", "Nguyễn HR", "[]");
    when(repository.findByCompanyIdAndActiveTrue(COMPANY_ID)).thenReturn(Optional.of(existing));
    when(repository.maxVersionNumber(COMPANY_ID)).thenReturn(1);
    when(repository.saveAndFlush(any(FormulaSet.class)))
        .thenAnswer(inv -> assignIdIfMissing(inv.getArgument(0)));

    SaveFormulaSetRequest request =
        new SaveFormulaSetRequest(
            1,
            "Thêm lương theo công",
            List.of(
                new FormulaItemRequest(
                    "luong_theo_cong",
                    "Lương theo công",
                    FormulaItemKind.TAXABLE_INCOME,
                    1,
                    "luong_co_ban / cong_chuan * cong_thuc_te")));

    FormulaSetResponse saved = service.saveNewVersion(COMPANY_ID, request);

    assertThat(existing.isActive()).isFalse();
    assertThat(saved.versionNumber()).isEqualTo(2);
    assertThat(saved.active()).isTrue();
    assertThat(saved.items()).hasSize(1);
    assertThat(saved.items().getFirst().code()).isEqualTo("luong_theo_cong");
    verify(repository, times(2)).saveAndFlush(any(FormulaSet.class));
    verify(audit).record(any(AuditEntry.class));
  }

  @Test
  void rejectsStaleExpectedVersionNumberWithConflict() {
    FormulaSet existing = new FormulaSet(GROUP_ID, COMPANY_ID, 2, "v2", "Nguyễn HR", "[]");
    when(repository.findByCompanyIdAndActiveTrue(COMPANY_ID)).thenReturn(Optional.of(existing));

    SaveFormulaSetRequest stale =
        new SaveFormulaSetRequest(
            1,
            "Stale",
            List.of(
                new FormulaItemRequest(
                    "a", "A", FormulaItemKind.TAXABLE_INCOME, 1, "luong_co_ban")));

    assertThatThrownBy(() -> service.saveNewVersion(COMPANY_ID, stale))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex ->
            assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.CONFLICT));
  }

  @Test
  void listsVersionsAndRestoresHistoricalVersion() {
    String itemsJson =
        "[{\"code\":\"luong_cb\",\"name\":\"Lương\",\"kind\":\"TAXABLE_INCOME\","
            + "\"displayOrder\":1,\"expression\":\"luong_co_ban\","
            + "\"ast\":{\"type\":\"var\",\"name\":\"luong_co_ban\",\"start\":0,\"end\":12}}]";
    FormulaSet v1 = new FormulaSet(GROUP_ID, COMPANY_ID, 1, "v1", "HR", itemsJson);
    FormulaSet v2 = new FormulaSet(GROUP_ID, COMPANY_ID, 2, "v2", "HR", itemsJson);
    UUID v1Id = UUID.randomUUID();
    when(repository.findByCompanyIdOrderByVersionNumberDesc(COMPANY_ID, PageRequest.of(0, 20)))
        .thenReturn(new PageImpl<>(List.of(v2, v1)));
    when(repository.findByIdAndCompanyId(v1Id, COMPANY_ID)).thenReturn(Optional.of(v1));
    when(repository.findByCompanyIdAndActiveTrue(COMPANY_ID)).thenReturn(Optional.of(v2));
    when(repository.maxVersionNumber(COMPANY_ID)).thenReturn(2);
    when(repository.saveAndFlush(any(FormulaSet.class)))
        .thenAnswer(inv -> assignIdIfMissing(inv.getArgument(0)));

    assertThat(service.listVersions(COMPANY_ID, PageRequest.of(0, 20)).content()).hasSize(2);
    FormulaSetResponse restored = service.restoreVersion(COMPANY_ID, v1Id);
    assertThat(restored.versionNumber()).isEqualTo(3);
    assertThat(v2.isActive()).isFalse();
    verify(audit).record(any(AuditEntry.class));
  }

  private static FormulaSet assignIdIfMissing(FormulaSet entity) {
    if (entity.getId() == null) {
      ReflectionTestUtils.setField(entity, "id", UUID.randomUUID());
    }
    return entity;
  }
}
