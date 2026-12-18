package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.internal.dto.CompanyRequest;
import vn.hrmpig.organization.internal.service.CompanyService;
import vn.hrmpig.payroll.internal.dto.TaxTableType;
import vn.hrmpig.payroll.internal.entity.BankExportTemplate;
import vn.hrmpig.payroll.internal.entity.EmployeeSalary;
import vn.hrmpig.payroll.internal.entity.FormulaSet;
import vn.hrmpig.payroll.internal.entity.OvertimeRate;
import vn.hrmpig.payroll.internal.entity.PayrollRun;
import vn.hrmpig.payroll.internal.entity.Payslip;
import vn.hrmpig.payroll.internal.entity.SalaryValues;
import vn.hrmpig.payroll.internal.entity.TaxTable;
import vn.hrmpig.payroll.internal.repository.BankExportTemplateRepository;
import vn.hrmpig.payroll.internal.repository.EmployeeSalaryRepository;
import vn.hrmpig.payroll.internal.repository.FormulaSetRepository;
import vn.hrmpig.payroll.internal.repository.OvertimeRateRepository;
import vn.hrmpig.payroll.internal.repository.PayrollRunRepository;
import vn.hrmpig.payroll.internal.repository.PayslipRepository;
import vn.hrmpig.payroll.internal.repository.TaxTableRepository;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * Verifies cross-company RLS isolation on {@code pay_formula_set}, {@code pay_tax_table}, and
 * {@code pay_overtime_rate} (TC-15).
 */
@SpringBootTest(
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "management.health.mail.enabled=false"
    })
class PayrollRepositoryIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(970_000_000_000L);

  @Autowired private CurrentTenant tenant;
  @Autowired private TransactionTemplate tx;
  @Autowired private OrganizationFacade organization;
  @Autowired private CompanyService companies;
  @Autowired private FormulaSetRepository formulaSets;
  @Autowired private TaxTableRepository taxTables;
  @Autowired private OvertimeRateRepository overtimeRates;
  @Autowired private EmployeeSalaryRepository employeeSalaries;
  @Autowired private PayrollRunRepository payrollRuns;
  @Autowired private PayslipRepository payslips;
  @Autowired private BankExportTemplateRepository bankTemplates;

  @Test
  void isolatesPayrollDataAcrossCompaniesViaRls() {
    UUID groupId = organization.groupId();
    TenantContext groupCtx = new TenantContext(groupId, Set.of(), true);
    UUID companyA =
        tenant.callAs(
            groupCtx,
            () ->
                tx.execute(s -> {
                  String c = "RA" + (SEQ.incrementAndGet() % 10000);
                  return companies
                      .create(new CompanyRequest(c, "A " + c, c, null, null, null))
                      .id();
                }));
    UUID companyB =
        tenant.callAs(
            groupCtx,
            () ->
                tx.execute(s -> {
                  String c = "RB" + (SEQ.incrementAndGet() % 10000);
                  return companies
                      .create(new CompanyRequest(c, "B " + c, c, null, null, null))
                      .id();
                }));

    TenantContext ctxA = new TenantContext(groupId, Set.of(companyA), false);
    TenantContext ctxB = new TenantContext(groupId, Set.of(companyB), false);

    UUID formulaIdA =
        tenant.callAs(
            ctxA,
            () ->
                tx.execute(s ->
                    formulaSets
                        .saveAndFlush(new FormulaSet(groupId, companyA, 1, "A", "HR", "[]"))
                        .getId()));
    UUID taxIdA =
        tenant.callAs(
            ctxA,
            () ->
                tx.execute(s ->
                    taxTables
                        .saveAndFlush(
                            new TaxTable(
                                groupId,
                                companyA,
                                TaxTableType.FAMILY_DEDUCTION,
                                LocalDate.of(2026, 1, 1),
                                "A",
                                "{\"selfDeduction\":11000000,\"dependentDeduction\":4400000}"))
                        .getId()));
    tenant.runAs(
        ctxA,
        () ->
            tx.executeWithoutResult(
                s -> overtimeRates.saveAndFlush(new OvertimeRate(groupId, companyA))));
    UUID empIdA = UUID.randomUUID();
    UUID salaryIdA =
        tenant.callAs(
            ctxA,
            () ->
                tx.execute(s ->
                    employeeSalaries
                        .saveAndFlush(
                            new EmployeeSalary(
                                groupId,
                                companyA,
                                empIdA,
                                new SalaryValues(
                                    LocalDate.of(2026, 1, 1),
                                    10_000_000L,
                                    10_000_000L,
                                    0L,
                                    0L,
                                    null,
                                    0,
                                    "0011223344",
                                    "VCB",
                                    null,
                                    null)))
                        .getId()));

    UUID runIdA =
        tenant.callAs(
            ctxA,
            () ->
                tx.execute(s ->
                    payrollRuns
                        .saveAndFlush(
                            new PayrollRun(
                                groupId,
                                companyA,
                                YearMonth.of(2027, 3),
                                new PayrollRun.RunConfigRef(
                                    UUID.randomUUID(), 1, formulaIdA, 1, null, null, taxIdA, "{}")))
                        .getId()));
    UUID payslipIdA =
        tenant.callAs(
            ctxA,
            () ->
                tx.execute(s ->
                    payslips
                        .saveAndFlush(
                            new Payslip(
                                groupId,
                                companyA,
                                runIdA,
                                new Payslip.EmployeeRef(
                                    empIdA,
                                    null,
                                    UUID.randomUUID(),
                                    "NV001",
                                    "Nguyen A",
                                    "Phong A",
                                    false,
                                    "0011223344",
                                    "VCB",
                                    "HN")))
                        .getId()));
    UUID bankTplIdA =
        tenant.callAs(
            ctxA,
            () ->
                tx.execute(s ->
                    bankTemplates
                        .saveAndFlush(
                            new BankExportTemplate(
                                groupId,
                                companyA,
                                new BankExportTemplate.TemplateSpec(
                                    "Mau chuan",
                                    "STANDARD",
                                    true,
                                    "Luong {month}",
                                    "[{\"fieldKey\":\"EMPLOYEE_CODE\",\"headerTitle\":\"Ma"
                                        + " NV\"}]")))
                        .getId()));

    tenant.runAs(
        ctxB,
        () ->
            tx.executeWithoutResult(s -> {
              assertThat(formulaSets.findById(formulaIdA)).isEmpty();
              assertThat(formulaSets.findByCompanyIdAndActiveTrue(companyA)).isEmpty();
              assertThat(taxTables.findById(taxIdA)).isEmpty();
              assertThat(taxTables.findByCompanyIdOrderByTableTypeAscEffectiveFromDesc(companyA))
                  .isEmpty();
              assertThat(overtimeRates.findByCompanyId(companyA)).isEmpty();
              assertThat(employeeSalaries.findById(salaryIdA)).isEmpty();
              assertThat(
                      employeeSalaries.findTop200ByCompanyIdAndEmployeeIdOrderByEffectiveFromDesc(
                          companyA, empIdA))
                  .isEmpty();
              assertThat(payrollRuns.findById(runIdA)).isEmpty();
              assertThat(payrollRuns.findByCompanyIdOrderByMonthDesc(companyA)).isEmpty();
              assertThat(payslips.findById(payslipIdA)).isEmpty();
              assertThat(payslips.findByPayRunIdOrderByEmployeeCodeAsc(runIdA)).isEmpty();
              assertThat(bankTemplates.findById(bankTplIdA)).isEmpty();
              assertThat(bankTemplates.findByCompanyIdOrderByIsDefaultDescNameAsc(companyA))
                  .isEmpty();
              assertThat(BigDecimal.ONE).isNotNull();
            }));
  }
}
