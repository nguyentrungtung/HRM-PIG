package vn.hrmpig.payroll.internal.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.MyPayslipSummaryResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipDetailResponse;
import vn.hrmpig.payroll.internal.entity.PayrollRun;
import vn.hrmpig.payroll.internal.entity.PayrollRunStatus;
import vn.hrmpig.payroll.internal.entity.Payslip;
import vn.hrmpig.payroll.internal.repository.PayrollRunRepository;
import vn.hrmpig.payroll.internal.repository.PayslipRepository;
import vn.hrmpig.payroll.internal.service.PayrollExportService.ExportFile;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/**
 * Self-service payslip access for logged-in employees (US-36, UC-21, BR-30, AC8, AC9) plus HR PDF
 * download. Strictly enforces ownership ({@code payslip.employeeId == self.id}, 403 on IDOR) and
 * {@code CLOSED} run status (404 when unclosed).
 */
@Service
public class MyPayslipService {

  private final PayrollRunRepository runs;
  private final PayslipRepository payslips;
  private final PayrollGuard guard;
  private final EmployeeFacade employees;
  private final OrganizationFacade organizations;
  private final PayslipPdfRenderer pdfRenderer;
  private final AuditFacade audit;
  private final JsonMapper json;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  MyPayslipService(
      PayrollRunRepository runs,
      PayslipRepository payslips,
      PayrollGuard guard,
      EmployeeFacade employees,
      OrganizationFacade organizations,
      PayslipPdfRenderer pdfRenderer,
      AuditFacade audit,
      JsonMapper json) {
    this.runs = runs;
    this.payslips = payslips;
    this.guard = guard;
    this.employees = employees;
    this.organizations = organizations;
    this.pdfRenderer = pdfRenderer;
    this.audit = audit;
    this.json = json;
  }

  /** Lists the authenticated employee's published ({@code CLOSED}) payslips newest month first. */
  @Transactional(readOnly = true)
  public List<MyPayslipSummaryResponse> listMine() {
    CallerAccess caller = guard.caller();
    EmployeeProfile me = employees.profileByAccount(caller.accountId()).orElse(null);
    if (me == null) {
      return List.of();
    }
    List<Payslip> list =
        payslips.findByEmployeeAndRunStatus(me.companyId(), me.id(), PayrollRunStatus.CLOSED);
    Map<UUID, PayrollRun> runById =
        runs.findAllById(list.stream().map(Payslip::getPayRunId).distinct().toList()).stream()
            .collect(Collectors.toMap(PayrollRun::getId, Function.identity()));
    return list.stream()
        .map(p -> toMySummary(p, runById.get(p.getPayRunId())))
        .filter(r -> r != null)
        .toList();
  }

  /**
   * Reads full itemized detail of one own {@code CLOSED} payslip and logs {@code VIEW_SENSITIVE}.
   */
  @Transactional
  public PayslipDetailResponse getMine(UUID payslipId) {
    CallerAccess caller = guard.caller();
    OwnedPayslip owned = resolveOwnClosed(caller, payslipId);
    recordAudit(
        owned.run().getCompanyId(),
        caller,
        AuditAction.VIEW_SENSITIVE,
        payslipId,
        List.of("selfPayslip"));
    return PayrollRunMapper.toPayslipDetail(owned.run(), owned.payslip(), json);
  }

  /** Renders and exports a Vietnamese Unicode PDF of one own {@code CLOSED} payslip (AC8). */
  @Transactional
  public ExportFile exportMyPdf(UUID payslipId) {
    CallerAccess caller = guard.caller();
    OwnedPayslip owned = resolveOwnClosed(caller, payslipId);
    PayslipDetailResponse detail =
        PayrollRunMapper.toPayslipDetail(owned.run(), owned.payslip(), json);
    String companyName =
        organizations
            .companyNames(List.of(owned.run().getCompanyId()))
            .getOrDefault(owned.run().getCompanyId(), "");
    byte[] pdf = pdfRenderer.render(companyName, detail);
    recordAudit(
        owned.run().getCompanyId(),
        caller,
        AuditAction.EXPORT,
        payslipId,
        List.of("selfPayslipPdf"));
    return new ExportFile(
        "phieu-luong-" + detail.month() + "-" + detail.employeeCode() + ".pdf", pdf);
  }

  /** Renders a Vietnamese Unicode PDF of any employee payslip in {@code runId} for HR. */
  @Transactional
  public ExportFile exportHrPdf(UUID companyId, UUID runId, UUID payslipId) {
    CallerAccess caller = guard.requireCompanySensitive(companyId, Action.VIEW);
    PayrollRun run =
        runs.findByIdAndCompanyId(runId, companyId)
            .orElseThrow(() ->
                new BusinessException(PayrollErrorCode.RUN_NOT_FOUND, "Payroll run not found"));
    Payslip slip =
        payslips
            .findByIdAndPayRunIdAndCompanyId(payslipId, runId, companyId)
            .orElseThrow(() ->
                new BusinessException(PayrollErrorCode.PAYSLIP_NOT_FOUND, "Payslip not found"));
    PayslipDetailResponse detail = PayrollRunMapper.toPayslipDetail(run, slip, json);
    String companyName = organizations.companyNames(List.of(companyId)).getOrDefault(companyId, "");
    byte[] pdf = pdfRenderer.render(companyName, detail);
    recordAudit(companyId, caller, AuditAction.EXPORT, payslipId, List.of("hrPayslipPdf"));
    return new ExportFile(
        "phieu-luong-" + detail.month() + "-" + detail.employeeCode() + ".pdf", pdf);
  }

  private OwnedPayslip resolveOwnClosed(CallerAccess caller, UUID payslipId) {
    EmployeeProfile me =
        employees
            .profileByAccount(caller.accountId())
            .orElseThrow(() ->
                new BusinessException(CommonErrorCode.FORBIDDEN, "No linked employee profile"));
    Payslip slip =
        payslips
            .findById(payslipId)
            .orElseThrow(() ->
                new BusinessException(PayrollErrorCode.PAYSLIP_NOT_FOUND, "Payslip not found"));
    if (!slip.getEmployeeId().equals(me.id())) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "Cannot access another employee's payslip");
    }
    PayrollRun run =
        runs.findByIdAndCompanyId(slip.getPayRunId(), me.companyId())
            .orElseThrow(() ->
                new BusinessException(PayrollErrorCode.PAYSLIP_NOT_FOUND, "Payslip not found"));
    if (run.getStatus() != PayrollRunStatus.CLOSED) {
      throw new BusinessException(
          PayrollErrorCode.PAYSLIP_NOT_FOUND, "Payslip is not published yet");
    }
    return new OwnedPayslip(run, slip);
  }

  private static MyPayslipSummaryResponse toMySummary(Payslip p, PayrollRun run) {
    if (run == null) {
      return null;
    }
    return new MyPayslipSummaryResponse(
        p.getId(),
        run.getMonth().toString(),
        run.getClosedAt(),
        p.getStandardUnits(),
        p.getPaidUnits(),
        p.getGrossAmount(),
        p.getInsuranceAmount(),
        p.getPitAmount(),
        p.getNetAmount());
  }

  private void recordAudit(
      UUID companyId, CallerAccess caller, AuditAction action, UUID entityId, List<String> fields) {
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            action,
            PayrollRunService.ENTITY_PAYSLIP,
            entityId,
            fields));
  }

  private record OwnedPayslip(PayrollRun run, Payslip payslip) {}
}
