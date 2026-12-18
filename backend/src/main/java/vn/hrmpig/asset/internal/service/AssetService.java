package vn.hrmpig.asset.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.asset.internal.dto.AssetAssignRequest;
import vn.hrmpig.asset.internal.dto.AssetRequest;
import vn.hrmpig.asset.internal.dto.AssetResponse;
import vn.hrmpig.asset.internal.dto.AssetReturnRequest;
import vn.hrmpig.asset.internal.dto.AssetStatusRequest;
import vn.hrmpig.asset.internal.entity.Asset;
import vn.hrmpig.asset.internal.entity.AssetCondition;
import vn.hrmpig.asset.internal.entity.AssetDetails;
import vn.hrmpig.asset.internal.entity.AssetEvent;
import vn.hrmpig.asset.internal.entity.AssetEventAction;
import vn.hrmpig.asset.internal.entity.AssetStatus;
import vn.hrmpig.asset.internal.entity.AssetStatusChange;
import vn.hrmpig.asset.internal.entity.AssetType;
import vn.hrmpig.asset.internal.repository.AssetEventRepository;
import vn.hrmpig.asset.internal.repository.AssetRepository;
import vn.hrmpig.asset.internal.repository.AssetTypeRepository;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.text.HtmlSanitizer;

/**
 * Asset writes: catalogue creation/editing, generated codes, assignment, return and status changes
 * (BR-31). Read queries live in {@link AssetQueryService}; photo I/O lives in {@link
 * AssetPhotoService}.
 */
@Service
public class AssetService {

  private final AssetRepository assets;
  private final AssetTypeRepository types;
  private final AssetEventRepository events;
  private final AssetGuard guard;
  private final AssetQueryService queries;
  private final EmployeeFacade employees;
  private final OrganizationFacade orgs;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AssetService(
      AssetRepository assets,
      AssetTypeRepository types,
      AssetEventRepository events,
      AssetGuard guard,
      AssetQueryService queries,
      EmployeeFacade employees,
      OrganizationFacade orgs,
      Clock clock) {
    this.assets = assets;
    this.types = types;
    this.events = events;
    this.guard = guard;
    this.queries = queries;
    this.employees = employees;
    this.orgs = orgs;
    this.clock = clock;
  }

  /** Adds an asset In stock; generates the code when none is given. */
  @Transactional
  public AssetResponse create(UUID companyId, AssetRequest request) {
    final CallerAccess caller = guard.require(companyId, Action.CREATE);
    AssetType type = typeOf(types.lockById(request.typeId()), companyId);
    if (!type.isActive()) {
      throw new BusinessException(AssetErrorCode.ASSET_TYPE_INACTIVE, "Asset type is inactive");
    }
    String code = AssetQueryService.blankToNull(request.code());
    if (code == null) {
      code = nextCode(type);
    } else if (assets.codeTaken(companyId, code)) {
      throw codeTaken();
    }
    Asset asset =
        new Asset(
            orgs.groupId(),
            companyId,
            type.getId(),
            code,
            AssetQueryService.blankToNull(request.sourceRef()));
    describe(asset, type.getId(), code, request);
    Asset saved = saveChecked(asset);
    record(saved, AssetEventAction.CREATED, null, LocalDate.now(clock), caller, null);
    return queries.toResponse(saved);
  }

  /** Edits the details; status and holder change only through their own actions. */
  @Transactional
  public AssetResponse update(UUID id, AssetRequest request) {
    Asset asset = queries.find(id);
    guard.require(asset.getCompanyId(), Action.UPDATE);
    if (request.version() == null || request.version() != asset.getVersion()) {
      throw new OptimisticLockingFailureException("Asset was changed by someone else");
    }
    AssetType type = typeOf(types.findById(request.typeId()), asset.getCompanyId());
    String code = AssetQueryService.blankToNull(request.code());
    if (code == null) {
      code = asset.getCode();
    } else if (assets.codeTakenByOther(asset.getCompanyId(), code, asset.getId())) {
      throw codeTaken();
    }
    describe(asset, type.getId(), code, request);
    return queries.toResponse(saveChecked(asset));
  }

  /** Gives the asset to an employee or places it at a unit of the same company. */
  @Transactional
  public AssetResponse assign(UUID id, AssetAssignRequest request) {
    Asset asset = queries.find(id);
    final CallerAccess caller = guard.require(asset.getCompanyId(), Action.UPDATE);
    checkPlace(asset.getCompanyId(), request);
    AssetStatus next = AssetRules.assign(asset.getStatus());
    asset.place(
        next,
        request.employeeId(),
        request.unitId(),
        AssetQueryService.blankToNull(request.locationNote()),
        request.date());
    Asset saved = assets.save(asset);
    record(saved, AssetEventAction.ASSIGNED, null, request.date(), caller, request.note());
    return queries.toResponse(saved);
  }

  /** Takes the asset back; the condition decides the new status. */
  @Transactional
  public AssetResponse takeBack(UUID id, AssetReturnRequest request) {
    Asset asset = queries.find(id);
    final CallerAccess caller = guard.require(asset.getCompanyId(), Action.UPDATE);
    asset.release(AssetRules.returned(asset.getStatus(), request.condition()));
    Asset saved = assets.save(asset);
    record(
        saved,
        AssetEventAction.RETURNED,
        request.condition(),
        request.date(),
        caller,
        request.note());
    return queries.toResponse(saved);
  }

  /** Marks broken, lost, repaired or disposed (DELETE right for disposal). */
  @Transactional
  public AssetResponse changeStatus(UUID id, AssetStatusRequest request) {
    Asset asset = queries.find(id);
    Action needed = request.change() == AssetStatusChange.DISPOSE ? Action.DELETE : Action.UPDATE;
    final CallerAccess caller = guard.require(asset.getCompanyId(), needed);
    asset.setStatus(AssetRules.change(asset.getStatus(), asset.isPlaced(), request.change()));
    Asset saved = assets.save(asset);
    record(saved, AssetEventAction.STATUS_CHANGED, null, request.date(), caller, request.note());
    return queries.toResponse(saved);
  }

  private static AssetType typeOf(Optional<AssetType> found, UUID companyId) {
    return found
        .filter(type -> type.getCompanyId().equals(companyId))
        .orElseThrow(() ->
            new BusinessException(AssetErrorCode.ASSET_TYPE_NOT_FOUND, "Asset type not found"));
  }

  /** Exactly one place, and it belongs to the asset's company (a working employee or a unit). */
  private void checkPlace(UUID companyId, AssetAssignRequest request) {
    if ((request.employeeId() == null) == (request.unitId() == null)) {
      throw new BusinessException(
          AssetErrorCode.ASSET_INVALID_PLACE, "Give exactly one of employeeId and unitId");
    }
    boolean valid =
        request.employeeId() != null
            ? employees
                .summary(request.employeeId())
                .map(e -> e.companyId().equals(companyId) && e.working())
                .orElse(false)
            : orgs.unitCompanyId(request.unitId()).map(companyId::equals).orElse(false);
    if (!valid) {
      throw new BusinessException(
          AssetErrorCode.ASSET_INVALID_PLACE, "The holder or unit is not in this company");
    }
  }

  private String nextCode(AssetType type) {
    String code;
    do {
      code = String.format(Locale.ROOT, "%s-%04d", type.getCodePrefix(), type.takeNextSeq());
    } while (assets.codeTaken(type.getCompanyId(), code));
    types.save(type);
    return code;
  }

  private void describe(Asset asset, UUID typeId, String code, AssetRequest request) {
    asset.describe(
        typeId,
        code,
        new AssetDetails(
            request.name().trim(),
            AssetQueryService.blankToNull(request.serial()),
            request.value(),
            request.purchaseDate(),
            AssetQueryService.blankToNull(request.supplier()),
            HtmlSanitizer.clean(request.note())));
  }

  private Asset saveChecked(Asset asset) {
    try {
      return assets.saveAndFlush(asset);
    } catch (DataIntegrityViolationException e) {
      throw codeTaken();
    }
  }

  private void record(
      Asset asset,
      AssetEventAction action,
      AssetCondition condition,
      LocalDate date,
      CallerAccess caller,
      String note) {
    events.save(
        new AssetEvent(
            asset,
            action,
            condition,
            date,
            caller.accountId(),
            caller.email(),
            AssetQueryService.blankToNull(note),
            Instant.now(clock)));
  }

  private static BusinessException codeTaken() {
    return new BusinessException(
        AssetErrorCode.ASSET_CODE_TAKEN, "Another asset of the company has this code");
  }
}
