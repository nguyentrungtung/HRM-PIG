package vn.hrmpig.asset.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.asset.internal.entity.Asset;
import vn.hrmpig.asset.internal.entity.AssetCondition;
import vn.hrmpig.asset.internal.entity.AssetDetails;
import vn.hrmpig.asset.internal.entity.AssetEvent;
import vn.hrmpig.asset.internal.entity.AssetEventAction;
import vn.hrmpig.asset.internal.entity.AssetStatus;
import vn.hrmpig.asset.internal.entity.AssetType;
import vn.hrmpig.asset.internal.repository.AssetEventRepository;
import vn.hrmpig.asset.internal.repository.AssetRepository;
import vn.hrmpig.asset.internal.repository.AssetTypeRepository;
import vn.hrmpig.asset.internal.service.AssetOpeningRowParser.ParsedRow;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.excel.ExcelImports;
import vn.hrmpig.shared.excel.ExcelRow;
import vn.hrmpig.shared.excel.ExcelSheets;
import vn.hrmpig.shared.excel.RowError;
import vn.hrmpig.shared.text.HtmlSanitizer;

/**
 * Opening assets from Excel (US-53, BR-44, AC5, AC6). Validates all rows before writing
 * (all-or-nothing), upserts idempotently on {@code (company_id, upper(code))}, and appends {@link
 * AssetEvent} only when the holder or placement actually changes.
 */
@Service
public class AssetOpeningImportService {

  private static final String ENTITY_TYPE = "ASSET";
  private static final String SOURCE_REF = "OPENING_IMPORT";
  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final AssetRepository assets;
  private final AssetTypeRepository types;
  private final AssetEventRepository events;
  private final EmployeeFacade employees;
  private final OrganizationFacade orgs;
  private final AssetGuard guard;
  private final AuditFacade audit;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AssetOpeningImportService(
      AssetRepository assets,
      AssetTypeRepository types,
      AssetEventRepository events,
      EmployeeFacade employees,
      OrganizationFacade orgs,
      AssetGuard guard,
      AuditFacade audit,
      Clock clock) {
    this.assets = assets;
    this.types = types;
    this.events = events;
    this.employees = employees;
    this.orgs = orgs;
    this.guard = guard;
    this.audit = audit;
    this.clock = clock;
  }

  /** Builds the .xlsx template with header row and Vietnamese guide sheet. */
  public static byte[] template() {
    return ExcelSheets.template("Tài sản đầu kỳ", AssetOpeningRowParser.COLUMNS);
  }

  /** Verifies caller permissions before decompressing or parsing an uploaded workbook. */
  public void checkImportAccess(UUID companyId) {
    guard.require(companyId, Action.CREATE);
  }

  /**
   * Validates every row and idempotently upserts all opening assets; throws 422 {@code
   * COMMON_IMPORT_ROWS_INVALID} without writing any row if any row fails validation.
   */
  @Transactional
  public int importRows(UUID companyId, List<ExcelRow> rows) {
    CallerAccess caller = guard.require(companyId, Action.CREATE);
    if (rows.isEmpty()) {
      return 0;
    }
    Map<String, AssetType> typesByKey = activeTypes(companyId);
    List<EmployeeSummary> activeEmps = employees.activeEmployees(companyId);
    Map<String, EmployeeSummary> empsByCode = scopedEmployees(companyId, caller, activeEmps);

    List<RowError> errors = new ArrayList<>();
    List<ParsedRow> parsed = AssetOpeningRowParser.parseAll(rows, typesByKey, empsByCode, errors);
    if (!errors.isEmpty()) {
      errors.sort(Comparator.comparingInt(RowError::row));
      throw ExcelImports.rowsInvalid(rows.size(), errors);
    }

    orgs.lockCompany(companyId);
    Set<String> upperCodes =
        parsed.stream().map(p -> p.code().toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
    Map<String, Asset> existingByUpper =
        assets.findByCompanyIdAndUpperCodeIn(companyId, upperCodes).stream()
            .collect(
                Collectors.toMap(
                    a -> a.getCode().toUpperCase(Locale.ROOT), Function.identity(), (a, b) -> a));

    AssetOpeningRowParser.validateExisting(
        companyId, caller, parsed, existingByUpper, holderLookup(activeEmps), errors);
    if (!errors.isEmpty()) {
      errors.sort(Comparator.comparingInt(RowError::row));
      throw ExcelImports.rowsInvalid(rows.size(), errors);
    }

    UUID groupId = orgs.groupId();
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    parsed.sort(Comparator.comparing(p -> p.code().toUpperCase(Locale.ROOT)));
    upsertAll(groupId, companyId, caller, today, parsed, existingByUpper);
    return parsed.size();
  }

  /**
   * Flushes new parent {@link Asset} rows before inserting {@link AssetEvent} children so Hibernate
   * {@code order_inserts} never executes child inserts ahead of newly created parents.
   */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  private void upsertAll(
      UUID groupId,
      UUID companyId,
      CallerAccess caller,
      LocalDate today,
      List<ParsedRow> parsed,
      Map<String, Asset> existingByUpper) {
    List<PendingNewEvent> newEvents = new ArrayList<>();
    for (ParsedRow item : parsed) {
      if (!existingByUpper.containsKey(item.code().toUpperCase(Locale.ROOT))) {
        newEvents.add(stageNewAsset(groupId, companyId, today, item));
      }
    }
    if (!newEvents.isEmpty()) {
      assets.flush();
      for (PendingNewEvent pending : newEvents) {
        recordEvent(pending.asset(), pending.action(), null, pending.eventDate(), caller);
        recordAudit(companyId, caller, AuditAction.CREATE, pending.asset().getId());
      }
    }
    for (ParsedRow item : parsed) {
      Asset existing = existingByUpper.get(item.code().toUpperCase(Locale.ROOT));
      if (existing != null) {
        updateExisting(companyId, caller, today, existing, item);
      }
    }
    assets.flush();
  }

  private Function<UUID, Optional<EmployeeSummary>> holderLookup(List<EmployeeSummary> activeEmps) {
    Map<UUID, Optional<EmployeeSummary>> cache = new HashMap<>();
    for (EmployeeSummary e : activeEmps) {
      cache.put(e.id(), Optional.of(e));
    }
    return id -> cache.computeIfAbsent(id, employees::summary);
  }

  private Map<String, AssetType> activeTypes(UUID companyId) {
    Map<String, AssetType> map = new HashMap<>();
    for (AssetType type : types.findByCompanyIdAndActiveTrueOrderByNameAsc(companyId)) {
      map.putIfAbsent(AssetOpeningRowParser.key(type.getCodePrefix()), type);
      map.putIfAbsent(AssetOpeningRowParser.key(type.getName()), type);
    }
    return map;
  }

  private static Map<String, EmployeeSummary> scopedEmployees(
      UUID companyId, CallerAccess caller, List<EmployeeSummary> activeEmps) {
    return activeEmps.stream()
        .filter(e -> caller.reaches(companyId, e.unitId(), e.accountId()))
        .collect(
            Collectors.toMap(
                e -> AssetOpeningRowParser.key(e.code()), Function.identity(), (a, b) -> a));
  }

  private PendingNewEvent stageNewAsset(
      UUID groupId, UUID companyId, LocalDate today, ParsedRow item) {
    Asset asset = new Asset(groupId, companyId, item.typeId(), item.code(), SOURCE_REF);
    asset.describe(item.typeId(), item.code(), toDetails(item, null));
    AssetEventAction action = AssetEventAction.CREATED;
    LocalDate eventDate = today;
    if (item.holder() != null) {
      asset.place(AssetStatus.IN_USE, item.holder().id(), null, null, item.assignedDate());
      action = AssetEventAction.ASSIGNED;
      eventDate = item.assignedDate();
    }
    return new PendingNewEvent(assets.save(asset), action, eventDate);
  }

  private record PendingNewEvent(Asset asset, AssetEventAction action, LocalDate eventDate) {}

  private void updateExisting(
      UUID companyId, CallerAccess caller, LocalDate today, Asset existing, ParsedRow item) {
    existing.describe(
        item.typeId(), existing.getCode(), toDetails(item, existing.getPurchaseDate()));
    AssetEventAction eventAction = null;
    AssetCondition condition = null;
    LocalDate eventDate = today;
    if (item.holder() != null) {
      boolean sameHolder =
          existing.getStatus() == AssetStatus.IN_USE
              && Objects.equals(existing.getHolderEmployeeId(), item.holder().id())
              && existing.getLocationUnitId() == null;
      if (!sameHolder) {
        existing.place(AssetStatus.IN_USE, item.holder().id(), null, null, item.assignedDate());
        eventAction = AssetEventAction.ASSIGNED;
        eventDate = item.assignedDate();
      } else if (!Objects.equals(existing.getSince(), item.assignedDate())) {
        existing.place(AssetStatus.IN_USE, item.holder().id(), null, null, item.assignedDate());
      }
    } else if (existing.isPlaced()) {
      existing.release(AssetStatus.IN_STOCK);
      eventAction = AssetEventAction.RETURNED;
      condition = AssetCondition.GOOD;
    }
    Asset saved = assets.save(existing);
    if (eventAction != null) {
      recordEvent(saved, eventAction, condition, eventDate, caller);
    }
    recordAudit(companyId, caller, AuditAction.UPDATE, saved.getId());
  }

  private static AssetDetails toDetails(ParsedRow item, LocalDate existingPurchaseDate) {
    return new AssetDetails(
        item.name(),
        item.serial(),
        item.value(),
        existingPurchaseDate,
        item.supplier(),
        HtmlSanitizer.clean(item.note()));
  }

  private void recordEvent(
      Asset asset,
      AssetEventAction action,
      AssetCondition condition,
      LocalDate date,
      CallerAccess caller) {
    events.save(
        new AssetEvent(
            asset,
            action,
            condition,
            date,
            caller.accountId(),
            caller.email(),
            "Nhập tài sản đầu kỳ",
            Instant.now(clock)));
  }

  private void recordAudit(UUID companyId, CallerAccess caller, AuditAction action, UUID assetId) {
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            action,
            ENTITY_TYPE,
            assetId,
            List.of("IMPORT")));
  }
}
