package vn.hrmpig.asset.internal.service;

import jakarta.persistence.criteria.Predicate;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.asset.AssetFacade;
import vn.hrmpig.asset.internal.dto.AssetAssignRequest;
import vn.hrmpig.asset.internal.dto.AssetEventResponse;
import vn.hrmpig.asset.internal.dto.AssetFilter;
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
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.shared.text.HtmlSanitizer;

/** Assets: catalogue, generated codes, holder or location, history and photo (BR-31). */
@Service
public class AssetService implements AssetFacade {

  /** Largest page: one page holds a whole label print (10 A4 sheets of 24). */
  static final int MAX_PAGE_SIZE = 240;

  private static final Set<String> PHOTO_TYPES = Set.of("image/jpeg", "image/png");
  private static final int PHOTO_MAX_BYTES = 5 * 1024 * 1024;

  private final AssetRepository assets;
  private final AssetTypeRepository types;
  private final AssetEventRepository events;
  private final AssetGuard guard;
  private final EmployeeFacade employees;
  private final OrganizationFacade orgs;
  private final AttachmentFacade attachments;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AssetService(
      AssetRepository assets,
      AssetTypeRepository types,
      AssetEventRepository events,
      AssetGuard guard,
      EmployeeFacade employees,
      OrganizationFacade orgs,
      AttachmentFacade attachments,
      Clock clock) {
    this.assets = assets;
    this.types = types;
    this.events = events;
    this.guard = guard;
    this.employees = employees;
    this.orgs = orgs;
    this.attachments = attachments;
    this.clock = clock;
  }

  /** One page of a company's assets, sorted by code. */
  @Transactional(readOnly = true)
  public PageResponse<AssetResponse> list(UUID companyId, AssetFilter filter, int page, int size) {
    guard.require(companyId, Action.VIEW);
    if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
      throw new BusinessException(
          AssetErrorCode.ASSET_INVALID_PAGE, "page >= 0 and 1 <= size <= " + MAX_PAGE_SIZE);
    }
    Page<Asset> found =
        assets.findAll(
            matching(companyId, filter), PageRequest.of(page, size, Sort.by("code").ascending()));
    Function<Asset, AssetResponse> mapper = mapperFor(companyId, found.getContent());
    return PageResponse.from(found.map(mapper));
  }

  /** One asset; another company's asset is not found (row-level security). */
  @Transactional(readOnly = true)
  public AssetResponse get(UUID id) {
    Asset asset = find(id);
    guard.require(asset.getCompanyId(), Action.VIEW);
    return toResponse(asset);
  }

  /** Adds an asset In stock; generates the code when none is given. */
  @Transactional
  public AssetResponse create(UUID companyId, AssetRequest request) {
    final CallerAccess caller = guard.require(companyId, Action.CREATE);
    AssetType type = typeOf(types.lockById(request.typeId()), companyId);
    if (!type.isActive()) {
      throw new BusinessException(AssetErrorCode.ASSET_TYPE_INACTIVE, "Asset type is inactive");
    }
    String code = blankToNull(request.code());
    if (code == null) {
      code = nextCode(type);
    } else if (assets.codeTaken(companyId, code)) {
      throw codeTaken();
    }
    Asset asset =
        new Asset(orgs.groupId(), companyId, type.getId(), code, blankToNull(request.sourceRef()));
    describe(asset, type.getId(), code, request);
    Asset saved = saveChecked(asset);
    record(saved, AssetEventAction.CREATED, null, LocalDate.now(clock), caller, null);
    return toResponse(saved);
  }

  /** Edits the details; status and holder change only through their own actions. */
  @Transactional
  public AssetResponse update(UUID id, AssetRequest request) {
    Asset asset = find(id);
    guard.require(asset.getCompanyId(), Action.UPDATE);
    if (request.version() == null || request.version() != asset.getVersion()) {
      throw new OptimisticLockingFailureException("Asset was changed by someone else");
    }
    AssetType type = typeOf(types.findById(request.typeId()), asset.getCompanyId());
    String code = blankToNull(request.code());
    if (code == null) {
      code = asset.getCode();
    } else if (assets.codeTakenByOther(asset.getCompanyId(), code, asset.getId())) {
      throw codeTaken();
    }
    describe(asset, type.getId(), code, request);
    return toResponse(saveChecked(asset));
  }

  /** Gives the asset to an employee or places it at a unit of the same company. */
  @Transactional
  public AssetResponse assign(UUID id, AssetAssignRequest request) {
    Asset asset = find(id);
    final CallerAccess caller = guard.require(asset.getCompanyId(), Action.UPDATE);
    checkPlace(asset.getCompanyId(), request);
    AssetStatus next = AssetRules.assign(asset.getStatus());
    asset.place(
        next,
        request.employeeId(),
        request.unitId(),
        blankToNull(request.locationNote()),
        request.date());
    Asset saved = assets.save(asset);
    record(saved, AssetEventAction.ASSIGNED, null, request.date(), caller, request.note());
    return toResponse(saved);
  }

  /** Takes the asset back; the condition decides the new status. */
  @Transactional
  public AssetResponse takeBack(UUID id, AssetReturnRequest request) {
    Asset asset = find(id);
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
    return toResponse(saved);
  }

  /** Marks broken, lost, repaired or disposed (DELETE right for disposal). */
  @Transactional
  public AssetResponse changeStatus(UUID id, AssetStatusRequest request) {
    Asset asset = find(id);
    Action needed = request.change() == AssetStatusChange.DISPOSE ? Action.DELETE : Action.UPDATE;
    final CallerAccess caller = guard.require(asset.getCompanyId(), needed);
    asset.setStatus(AssetRules.change(asset.getStatus(), asset.isPlaced(), request.change()));
    Asset saved = assets.save(asset);
    record(saved, AssetEventAction.STATUS_CHANGED, null, request.date(), caller, request.note());
    return toResponse(saved);
  }

  /** History of an asset, newest first. */
  @Transactional(readOnly = true)
  public List<AssetEventResponse> history(UUID id) {
    Asset asset = find(id);
    guard.require(asset.getCompanyId(), Action.VIEW);
    List<AssetEvent> rows = events.findByAssetIdOrderByCreatedAtDescIdDesc(id);
    Map<UUID, String> names = new HashMap<>();
    for (AssetEvent e : rows) {
      if (e.getHolderEmployeeId() != null) {
        names.computeIfAbsent(
            e.getHolderEmployeeId(),
            k -> employees.summary(k).map(EmployeeSummary::fullName).orElse(null));
      }
    }
    return rows.stream()
        .map(e ->
            new AssetEventResponse(
                e.getId(),
                e.getAction(),
                e.getStatus(),
                e.getHolderEmployeeId(),
                e.getHolderEmployeeId() == null ? null : names.get(e.getHolderEmployeeId()),
                e.getLocationUnitId(),
                e.getLocationNote(),
                e.getCondition(),
                e.getEventDate(),
                e.getActorEmail(),
                e.getNote(),
                e.getCreatedAt()))
        .toList();
  }

  /** Assets held by the employee record linked to the caller's account. */
  @Transactional(readOnly = true)
  public List<AssetResponse> mine() {
    final CallerAccess caller = guard.caller();
    Optional<EmployeeProfile> me = employees.profileByAccount(caller.accountId());
    if (me.isEmpty()) {
      return List.of();
    }
    List<Asset> held = assets.findByHolderEmployeeIdOrderByCodeAsc(me.get().id());
    return held.stream().map(this::toResponse).toList();
  }

  /** Stores or replaces the photo (JPEG/PNG, at most 5 MB, virus-scanned). */
  @Transactional
  public AssetResponse uploadPhoto(UUID id, MultipartFile file) {
    Asset asset = find(id);
    guard.require(asset.getCompanyId(), Action.UPDATE);
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException e) {
      throw new BusinessException(AssetErrorCode.ASSET_NO_PHOTO, "Cannot read the upload");
    }
    AttachmentFacade.StoredAttachment stored =
        attachments.store(
            asset.getCompanyId(),
            "asset",
            file.getOriginalFilename(),
            bytes,
            PHOTO_TYPES,
            PHOTO_MAX_BYTES);
    UUID previous = asset.getPhotoAttachmentId();
    asset.setPhotoAttachmentId(stored.id());
    Asset saved = assets.save(asset);
    if (previous != null) {
      assets.flush();
      attachments.delete(previous);
    }
    return toResponse(saved);
  }

  /** The photo, for HR with ASSETS:VIEW or the employee who holds the asset. */
  @Transactional(readOnly = true)
  public AttachmentFacade.AttachmentContent photo(UUID id) {
    Asset asset = find(id);
    if (!guard.can(asset.getCompanyId(), Action.VIEW) && !heldByCaller(asset)) {
      throw new AccessDeniedException("Missing ASSETS:VIEW");
    }
    if (asset.getPhotoAttachmentId() == null) {
      throw new BusinessException(AssetErrorCode.ASSET_NO_PHOTO, "Asset has no photo");
    }
    return attachments
        .read(asset.getPhotoAttachmentId())
        .orElseThrow(
            () -> new BusinessException(AssetErrorCode.ASSET_NO_PHOTO, "Asset has no photo"));
  }

  @Override
  @Transactional(readOnly = true)
  public List<HeldAsset> heldBy(UUID employeeId) {
    return assets.findByHolderEmployeeIdOrderByCodeAsc(employeeId).stream()
        .map(a -> new HeldAsset(a.getId(), a.getCode(), a.getName(), a.getSince()))
        .toList();
  }

  @Override
  @Transactional
  public CreatedAsset createFromSource(UUID companyId, NewAsset asset) {
    AssetResponse created =
        create(
            companyId,
            new AssetRequest(
                asset.typeId(),
                asset.code(),
                asset.name(),
                asset.serial(),
                asset.value(),
                asset.purchaseDate(),
                asset.supplier(),
                asset.note(),
                asset.sourceRef(),
                null));
    return new CreatedAsset(created.id(), created.code());
  }

  private boolean heldByCaller(Asset asset) {
    if (asset.getHolderEmployeeId() == null) {
      return false;
    }
    return employees
        .profileByAccount(guard.caller().accountId())
        .map(p -> p.id().equals(asset.getHolderEmployeeId()))
        .orElse(false);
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
            blankToNull(request.serial()),
            request.value(),
            request.purchaseDate(),
            blankToNull(request.supplier()),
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
            blankToNull(note),
            Instant.now(clock)));
  }

  private Asset find(UUID id) {
    return assets
        .findById(id)
        .orElseThrow(
            () -> new BusinessException(AssetErrorCode.ASSET_NOT_FOUND, "Asset not found"));
  }

  private AssetResponse toResponse(Asset asset) {
    return mapperFor(asset.getCompanyId(), List.of(asset)).apply(asset);
  }

  /** Maps a batch with one lookup of type names and holders. */
  private Function<Asset, AssetResponse> mapperFor(UUID companyId, List<Asset> batch) {
    Map<UUID, String> typeNames =
        types.findAllById(batch.stream().map(Asset::getTypeId).collect(Collectors.toSet())).stream()
            .collect(Collectors.toMap(AssetType::getId, AssetType::getName));
    Set<UUID> holderIds =
        batch.stream()
            .map(Asset::getHolderEmployeeId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    Map<UUID, EmployeeSummary> holders = holdersOf(companyId, holderIds);
    return asset -> {
      EmployeeSummary holder =
          asset.getHolderEmployeeId() == null ? null : holders.get(asset.getHolderEmployeeId());
      return new AssetResponse(
          asset.getId(),
          asset.getCompanyId(),
          asset.getTypeId(),
          typeNames.getOrDefault(asset.getTypeId(), ""),
          asset.getCode(),
          asset.getName(),
          asset.getSerial(),
          asset.getValue(),
          asset.getPurchaseDate(),
          asset.getSupplier(),
          asset.getStatus(),
          asset.getHolderEmployeeId(),
          holder == null ? null : holder.fullName(),
          holder == null ? null : holder.code(),
          asset.getLocationUnitId(),
          asset.getLocationNote(),
          asset.getSince(),
          asset.getPhotoAttachmentId() != null,
          asset.getNote(),
          asset.getSourceRef(),
          asset.getVersion());
    };
  }

  /** Holders by id: one company lookup for a large batch, else one lookup each. */
  private Map<UUID, EmployeeSummary> holdersOf(UUID companyId, Set<UUID> holderIds) {
    Map<UUID, EmployeeSummary> holders = new HashMap<>();
    if (holderIds.size() > 3) {
      employees.activeEmployees(companyId).stream()
          .filter(s -> holderIds.contains(s.id()))
          .forEach(s -> holders.put(s.id(), s));
    }
    holderIds.stream()
        .filter(id -> !holders.containsKey(id))
        .forEach(id -> employees.summary(id).ifPresent(s -> holders.put(id, s)));
    return holders;
  }

  private static Specification<Asset> matching(UUID companyId, AssetFilter f) {
    return (root, query, cb) -> {
      List<Predicate> where = new ArrayList<>();
      where.add(cb.equal(root.get("companyId"), companyId));
      if (f.typeId() != null) {
        where.add(cb.equal(root.get("typeId"), f.typeId()));
      }
      if (f.status() != null) {
        where.add(cb.equal(root.get("status"), f.status()));
      }
      if (f.unitId() != null) {
        where.add(cb.equal(root.get("locationUnitId"), f.unitId()));
      }
      if (f.holderEmployeeId() != null) {
        where.add(cb.equal(root.get("holderEmployeeId"), f.holderEmployeeId()));
      }
      if (f.ids() != null && !f.ids().isEmpty()) {
        where.add(root.get("id").in(f.ids()));
      }
      String q = blankToNull(f.q());
      if (q != null) {
        String like =
            "%"
                + q.toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_")
                + "%";
        where.add(
            cb.or(
                cb.like(cb.lower(root.get("code")), like, '\\'),
                cb.like(cb.lower(root.get("name")), like, '\\'),
                cb.like(cb.lower(root.get("serial")), like, '\\')));
      }
      return cb.and(where.toArray(Predicate[]::new));
    };
  }

  private static BusinessException codeTaken() {
    return new BusinessException(
        AssetErrorCode.ASSET_CODE_TAKEN, "Another asset of the company has this code");
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
