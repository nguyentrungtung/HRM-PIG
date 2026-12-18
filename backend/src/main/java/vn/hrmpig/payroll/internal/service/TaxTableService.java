package vn.hrmpig.payroll.internal.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.internal.dto.EffectiveTaxTablesResponse;
import vn.hrmpig.payroll.internal.dto.FamilyDeductionPayload;
import vn.hrmpig.payroll.internal.dto.InsurancePayload;
import vn.hrmpig.payroll.internal.dto.PitPayload;
import vn.hrmpig.payroll.internal.dto.PitPayload.PitBracketPayload;
import vn.hrmpig.payroll.internal.dto.TaxTableRequest;
import vn.hrmpig.payroll.internal.dto.TaxTableResponse;
import vn.hrmpig.payroll.internal.dto.TaxTableType;
import vn.hrmpig.payroll.internal.entity.TaxTable;
import vn.hrmpig.payroll.internal.repository.TaxTableRepository;
import vn.hrmpig.payroll.internal.service.tax.TaxCalculator;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.StaleEdits;

/** Manages effective-dated insurance, PIT bracket, and family deduction tables (US-32, BR-28). */
@Service
public class TaxTableService {

  private static final String ENTITY_TYPE = "PAYROLL_TAX_TABLE";
  private static final List<String> AUDIT_FIELDS = List.of("tableType", "effectiveFrom", "payload");

  /** Typed effective tables resolved for a payroll month. */
  public record EffectiveTables(TaxTable insuranceRow, TaxTable pitRow, TaxTable deductionRow) {}

  private final TaxTableRepository repository;
  private final OrganizationFacade organization;
  private final PayrollGuard guard;
  private final TaxCalculator calculator;
  private final AuditFacade audit;
  private final JsonMapper json;

  TaxTableService(
      TaxTableRepository repository,
      OrganizationFacade organization,
      PayrollGuard guard,
      TaxCalculator calculator,
      AuditFacade audit,
      JsonMapper json) {
    this.repository = repository;
    this.organization = organization;
    this.guard = guard;
    this.calculator = calculator;
    this.audit = audit;
    this.json = json;
  }

  /** Lists configured tables of {@code companyId}, optionally filtered by {@code tableType}. */
  @Transactional(readOnly = true)
  public List<TaxTableResponse> list(UUID companyId, TaxTableType tableType) {
    guard.require(companyId, Action.VIEW);
    List<TaxTable> rows =
        tableType == null
            ? repository.findByCompanyIdOrderByTableTypeAscEffectiveFromDesc(companyId)
            : repository.findByCompanyIdAndTableTypeOrderByEffectiveFromDesc(companyId, tableType);
    return rows.stream().map(this::toResponse).toList();
  }

  /** Resolves the effective tables for {@code month} (AC6). */
  @Transactional(readOnly = true)
  public EffectiveTaxTablesResponse effectiveForMonth(UUID companyId, YearMonth month) {
    guard.require(companyId, Action.VIEW);
    EffectiveTables tables = findEffectiveTables(companyId, month);
    return new EffectiveTaxTablesResponse(
        month.toString(),
        tables.insuranceRow() == null ? null : toResponse(tables.insuranceRow()),
        tables.pitRow() == null ? null : toResponse(tables.pitRow()),
        tables.deductionRow() == null ? null : toResponse(tables.deductionRow()));
  }

  /** Creates a new effective-dated table after validating its payload (AC7). */
  @Transactional
  public TaxTableResponse create(UUID companyId, TaxTableRequest request) {
    CallerAccess caller = guard.require(companyId, Action.CREATE);
    organization.lockCompany(companyId);
    if (repository.existsByCompanyIdAndTableTypeAndEffectiveFrom(
        companyId, request.tableType(), request.effectiveFrom())) {
      throw new BusinessException(
          PayrollErrorCode.TAX_TABLE_DUPLICATE_DATE,
          "A table of this type already exists for effective date " + request.effectiveFrom());
    }
    String payloadJson = validateAndSerialize(request);
    TaxTable saved =
        repository.saveAndFlush(
            new TaxTable(
                organization.groupId(),
                companyId,
                request.tableType(),
                request.effectiveFrom(),
                normalizeNote(request.note()),
                payloadJson));
    recordAudit(companyId, caller, AuditAction.CREATE, saved.getId());
    return toResponse(saved);
  }

  /** Updates an existing table with optimistic locking. */
  @Transactional
  public TaxTableResponse update(UUID companyId, UUID tableId, TaxTableRequest request) {
    final CallerAccess caller = guard.require(companyId, Action.UPDATE);
    organization.lockCompany(companyId);
    TaxTable table =
        repository
            .findByIdAndCompanyId(tableId, companyId)
            .orElseThrow(() ->
                new BusinessException(PayrollErrorCode.TAX_TABLE_NOT_FOUND, "Tax table not found"));
    if (table.getTableType() != request.tableType()) {
      throw new BusinessException(
          PayrollErrorCode.TAX_BRACKET_INVALID, "Cannot change tableType on update");
    }
    StaleEdits.check(request.version(), table.getVersion());
    if (repository.existsByCompanyIdAndTableTypeAndEffectiveFromAndIdNot(
        companyId, request.tableType(), request.effectiveFrom(), tableId)) {
      throw new BusinessException(
          PayrollErrorCode.TAX_TABLE_DUPLICATE_DATE,
          "Another table of this type already uses effective date " + request.effectiveFrom());
    }
    String payloadJson = validateAndSerialize(request);
    table.update(request.effectiveFrom(), normalizeNote(request.note()), payloadJson);
    TaxTable saved = repository.saveAndFlush(table);
    recordAudit(companyId, caller, AuditAction.UPDATE, saved.getId());
    return toResponse(saved);
  }

  /** Deletes an effective-dated table. */
  @Transactional
  public void delete(UUID companyId, UUID tableId) {
    CallerAccess caller = guard.require(companyId, Action.DELETE);
    TaxTable table =
        repository
            .findByIdAndCompanyId(tableId, companyId)
            .orElseThrow(() ->
                new BusinessException(PayrollErrorCode.TAX_TABLE_NOT_FOUND, "Tax table not found"));
    repository.delete(table);
    recordAudit(companyId, caller, AuditAction.DELETE, tableId);
  }

  /** Internal lookup of effective rows as of {@code month.atEndOfMonth()}. */
  EffectiveTables findEffectiveTables(UUID companyId, YearMonth month) {
    LocalDate asOf = month.atEndOfMonth();
    return new EffectiveTables(
        repository
            .findFirstByCompanyIdAndTableTypeAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                companyId, TaxTableType.INSURANCE, asOf)
            .orElse(null),
        repository
            .findFirstByCompanyIdAndTableTypeAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                companyId, TaxTableType.PIT_BRACKET, asOf)
            .orElse(null),
        repository
            .findFirstByCompanyIdAndTableTypeAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                companyId, TaxTableType.FAMILY_DEDUCTION, asOf)
            .orElse(null));
  }

  /** Internal seed helper without caller checks. */
  TaxTable seedRow(
      UUID groupId,
      UUID companyId,
      TaxTableType type,
      LocalDate effectiveFrom,
      String note,
      Object payload) {
    return repository.saveAndFlush(
        new TaxTable(
            groupId, companyId, type, effectiveFrom, note, json.writeValueAsString(payload)));
  }

  InsurancePayload readInsurance(TaxTable row) {
    return json.readValue(row.getPayloadJson(), InsurancePayload.class);
  }

  PitPayload readPit(TaxTable row) {
    return json.readValue(row.getPayloadJson(), PitPayload.class);
  }

  FamilyDeductionPayload readFamilyDeduction(TaxTable row) {
    return json.readValue(row.getPayloadJson(), FamilyDeductionPayload.class);
  }

  private String validateAndSerialize(TaxTableRequest request) {
    return switch (request.tableType()) {
      case INSURANCE -> json.writeValueAsString(calculator.validateInsurance(request.insurance()));
      case PIT_BRACKET -> {
        List<PitBracketPayload> normalized = calculator.validatePit(request.pit());
        yield json.writeValueAsString(new PitPayload(normalized));
      }
      case FAMILY_DEDUCTION -> {
        calculator.validateFamilyDeduction(request.familyDeduction());
        yield json.writeValueAsString(request.familyDeduction());
      }
    };
  }

  private TaxTableResponse toResponse(TaxTable row) {
    InsurancePayload ins = row.getTableType() == TaxTableType.INSURANCE ? readInsurance(row) : null;
    PitPayload pit = row.getTableType() == TaxTableType.PIT_BRACKET ? readPit(row) : null;
    FamilyDeductionPayload ded =
        row.getTableType() == TaxTableType.FAMILY_DEDUCTION ? readFamilyDeduction(row) : null;
    return new TaxTableResponse(
        row.getId(),
        row.getCompanyId(),
        row.getTableType(),
        row.getEffectiveFrom(),
        row.getNote(),
        ins,
        pit,
        ded,
        row.getVersion(),
        row.getUpdatedAt());
  }

  private void recordAudit(UUID companyId, CallerAccess caller, AuditAction action, UUID entityId) {
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            action,
            ENTITY_TYPE,
            entityId,
            AUDIT_FIELDS));
  }

  private static String normalizeNote(String note) {
    return note == null || note.isBlank() ? null : note.strip();
  }
}
