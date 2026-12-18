package vn.hrmpig.payroll.internal.service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.internal.dto.BankExportTemplateDtos;
import vn.hrmpig.payroll.internal.dto.BankExportTemplateDtos.BankExportColumnDto;
import vn.hrmpig.payroll.internal.dto.BankExportTemplateDtos.BankExportTemplateResponse;
import vn.hrmpig.payroll.internal.dto.BankExportTemplateDtos.SaveBankTemplateRequest;
import vn.hrmpig.payroll.internal.entity.BankExportField;
import vn.hrmpig.payroll.internal.entity.BankExportTemplate;
import vn.hrmpig.payroll.internal.entity.BankExportTemplate.TemplateSpec;
import vn.hrmpig.payroll.internal.repository.BankExportTemplateRepository;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.StaleEdits;

/** Manages configurable per-bank Excel payout templates per company (US-35, BR-29, Q1). */
@Service
public class BankExportTemplateService {

  private static final String ENTITY = "PAYROLL_BANK_TEMPLATE";
  private static final int MAX_COLUMNS = 15;
  private static final TypeReference<List<BankExportColumnDto>> COLUMNS_TYPE =
      new TypeReference<>() {};

  private final BankExportTemplateRepository repo;
  private final PayrollGuard guard;
  private final OrganizationFacade organizations;
  private final AuditFacade audit;
  private final JsonMapper json;

  BankExportTemplateService(
      BankExportTemplateRepository repo,
      PayrollGuard guard,
      OrganizationFacade organizations,
      AuditFacade audit,
      JsonMapper json) {
    this.repo = repo;
    this.guard = guard;
    this.organizations = organizations;
    this.audit = audit;
    this.json = json;
  }

  /** Lists bank export templates of {@code companyId}, default first then alphabetically. */
  @Transactional(readOnly = true)
  public List<BankExportTemplateResponse> list(UUID companyId) {
    guard.requireCompanySensitive(companyId, Action.VIEW);
    return repo.findByCompanyIdOrderByIsDefaultDescNameAsc(companyId).stream()
        .map(this::toResponse)
        .toList();
  }

  /** Creates a new bank export template under company lock for uniqueness and single default. */
  @Transactional
  public BankExportTemplateResponse create(UUID companyId, SaveBankTemplateRequest request) {
    final CallerAccess caller = guard.requireCompanySensitive(companyId, Action.CREATE);
    organizations.lockCompany(companyId);
    TemplateSpec spec = validatedSpec(request);
    assertUniqueName(companyId, spec.name(), null);
    if (spec.isDefault()) {
      clearExistingDefault(companyId);
    }
    BankExportTemplate saved =
        repo.saveAndFlush(new BankExportTemplate(organizations.groupId(), companyId, spec));
    recordAudit(companyId, caller, AuditAction.CREATE, saved.getId());
    return toResponse(saved);
  }

  /** Updates an existing bank export template with optimistic-lock verification. */
  @Transactional
  public BankExportTemplateResponse update(
      UUID companyId, UUID templateId, SaveBankTemplateRequest request) {
    final CallerAccess caller = guard.requireCompanySensitive(companyId, Action.UPDATE);
    organizations.lockCompany(companyId);
    BankExportTemplate entity = findTemplate(companyId, templateId);
    if (request.version() != null) {
      StaleEdits.check(request.version(), entity.getVersion());
    }
    TemplateSpec spec = validatedSpec(request);
    assertUniqueName(companyId, spec.name(), templateId);
    if (spec.isDefault() && !entity.isDefault()) {
      clearExistingDefault(companyId);
    }
    entity.apply(spec);
    BankExportTemplate saved = repo.saveAndFlush(entity);
    recordAudit(companyId, caller, AuditAction.UPDATE, saved.getId());
    return toResponse(saved);
  }

  /** Deletes a bank export template of {@code companyId}. */
  @Transactional
  public void delete(UUID companyId, UUID templateId) {
    final CallerAccess caller = guard.requireCompanySensitive(companyId, Action.DELETE);
    organizations.lockCompany(companyId);
    repo.delete(findTemplate(companyId, templateId));
    recordAudit(companyId, caller, AuditAction.DELETE, templateId);
  }

  /** Resolves the requested template, company default, or built-in 7-column standard template. */
  ResolvedTemplate resolveForExport(UUID companyId, UUID templateId) {
    if (templateId != null) {
      return toResolved(findTemplate(companyId, templateId));
    }
    return repo.findByCompanyIdAndIsDefaultTrue(companyId)
        .map(this::toResolved)
        .orElseGet(() ->
            new ResolvedTemplate(
                "Mẫu chuẩn (7 cột)",
                BankExportTemplateDtos.DEFAULT_NOTE_PATTERN,
                toResolvedColumns(BankExportTemplateDtos.STANDARD_COLUMNS)));
  }

  /** Idempotently seeds two sample bank templates for dev demo companies (PayrollDevSeed). */
  void seedDefaults(UUID groupId, UUID companyId) {
    if (!repo.findByCompanyIdOrderByIsDefaultDescNameAsc(companyId).isEmpty()) {
      return;
    }
    saveSeed(
        groupId,
        companyId,
        "Mẫu chuẩn chi lương (7 cột)",
        null,
        true,
        BankExportTemplateDtos.STANDARD_COLUMNS);
    saveSeed(
        groupId,
        companyId,
        "Mẫu Vietcombank (VCB)",
        "VCB",
        false,
        BankExportTemplateDtos.VCB_COLUMNS);
  }

  private void saveSeed(
      UUID groupId,
      UUID companyId,
      String name,
      String bankCode,
      boolean isDefault,
      List<BankExportColumnDto> cols) {
    repo.saveAndFlush(
        new BankExportTemplate(
            groupId,
            companyId,
            new TemplateSpec(
                name,
                bankCode,
                isDefault,
                BankExportTemplateDtos.DEFAULT_NOTE_PATTERN,
                json.writeValueAsString(cols))));
  }

  private BankExportTemplate findTemplate(UUID companyId, UUID templateId) {
    return repo.findByIdAndCompanyId(templateId, companyId)
        .orElseThrow(() ->
            new BusinessException(
                PayrollErrorCode.BANK_TEMPLATE_NOT_FOUND, "Bank export template not found"));
  }

  private void assertUniqueName(UUID companyId, String name, UUID excludeId) {
    boolean exists =
        excludeId == null
            ? repo.existsByCompanyIdAndNameIgnoreCase(companyId, name)
            : repo.existsByCompanyIdAndNameIgnoreCaseAndIdNot(companyId, name, excludeId);
    if (exists) {
      throw new BusinessException(
          PayrollErrorCode.BANK_TEMPLATE_DUPLICATE_NAME,
          "Bank export template name already exists");
    }
  }

  private void clearExistingDefault(UUID companyId) {
    repo.findByCompanyIdAndIsDefaultTrue(companyId)
        .ifPresent(current -> {
          current.clearDefault();
          repo.saveAndFlush(current);
        });
  }

  private TemplateSpec validatedSpec(SaveBankTemplateRequest req) {
    String name = req.name() == null ? "" : req.name().strip();
    if (name.isEmpty()) {
      throw new BusinessException(PayrollErrorCode.BANK_TEMPLATE_INVALID, "Name is required");
    }
    List<BankExportColumnDto> cols = validateColumns(req.columns());
    String code =
        req.bankCode() == null || req.bankCode().isBlank()
            ? null
            : req.bankCode().strip().toUpperCase(Locale.ROOT);
    String note =
        req.transferNotePattern() == null || req.transferNotePattern().isBlank()
            ? BankExportTemplateDtos.DEFAULT_NOTE_PATTERN
            : req.transferNotePattern().strip();
    return new TemplateSpec(name, code, req.isDefault(), note, json.writeValueAsString(cols));
  }

  private static List<BankExportColumnDto> validateColumns(List<BankExportColumnDto> raw) {
    if (raw == null || raw.isEmpty() || raw.size() > MAX_COLUMNS) {
      throw new BusinessException(
          PayrollErrorCode.BANK_TEMPLATE_INVALID, "Columns must contain 1.." + MAX_COLUMNS);
    }
    return raw.stream().map(BankExportTemplateService::normalizeColumn).toList();
  }

  private static BankExportColumnDto normalizeColumn(BankExportColumnDto col) {
    try {
      BankExportField field = col.resolvedField();
      String header = col.header().strip();
      if (header.isEmpty() || header.length() > 80) {
        throw new IllegalArgumentException("Header length invalid");
      }
      return new BankExportColumnDto(field.name(), header);
    } catch (RuntimeException e) {
      throw new BusinessException(
          PayrollErrorCode.BANK_TEMPLATE_INVALID, "Invalid column definition");
    }
  }

  private BankExportTemplateResponse toResponse(BankExportTemplate e) {
    return new BankExportTemplateResponse(
        e.getId(),
        e.getCompanyId(),
        e.getName(),
        e.getBankCode(),
        e.isDefault(),
        e.getTransferNotePattern(),
        json.readValue(e.getColumnsJson(), COLUMNS_TYPE),
        e.getVersion());
  }

  private ResolvedTemplate toResolved(BankExportTemplate e) {
    return new ResolvedTemplate(
        e.getName(),
        e.getTransferNotePattern(),
        toResolvedColumns(json.readValue(e.getColumnsJson(), COLUMNS_TYPE)));
  }

  private static List<ResolvedColumn> toResolvedColumns(List<BankExportColumnDto> cols) {
    return cols.stream().map(c -> new ResolvedColumn(c.resolvedField(), c.header())).toList();
  }

  private void recordAudit(UUID companyId, CallerAccess caller, AuditAction action, UUID id) {
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            action,
            ENTITY,
            id,
            List.of("columns")));
  }

  /** Validated template definition ready for Excel generation. */
  record ResolvedTemplate(String name, String transferNotePattern, List<ResolvedColumn> columns) {}

  /** Resolved column pair of allowlisted field and header label. */
  record ResolvedColumn(BankExportField field, String header) {}
}
