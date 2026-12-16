package vn.hrmpig.onboarding.internal.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.asset.AssetFacade;
import vn.hrmpig.employee.EmployeeHired;
import vn.hrmpig.employee.EmployeeLeavingCancelled;
import vn.hrmpig.employee.EmployeeLeavingRecorded;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.ChecklistStatus;
import vn.hrmpig.onboarding.internal.dto.ChecklistDetailResponse;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;
import vn.hrmpig.onboarding.internal.entity.Checklist;
import vn.hrmpig.onboarding.internal.entity.ChecklistItem;
import vn.hrmpig.onboarding.internal.entity.ChecklistItemStatus;
import vn.hrmpig.onboarding.internal.entity.ChecklistTemplate;
import vn.hrmpig.onboarding.internal.entity.ItemSourceKind;
import vn.hrmpig.onboarding.internal.entity.TemplateItemSpec;
import vn.hrmpig.onboarding.internal.repository.ChecklistItemRepository;
import vn.hrmpig.onboarding.internal.repository.ChecklistRepository;
import vn.hrmpig.onboarding.internal.repository.ChecklistTemplateRepository;
import vn.hrmpig.shared.BusinessException;

/**
 * Automatically creates and updates employee checklists when hires or leavings are recorded (US-46,
 * US-47, FR-56).
 */
@Service
@SuppressWarnings("PMD.ExcessiveImports")
public class OnboardingLifecycleService {

  private final ChecklistTemplateRepository templates;
  private final ChecklistRepository checklists;
  private final ChecklistItemRepository items;
  private final AssetFacade assets;
  private final IdentityFacade identity;
  private final OnboardingGuard guard;
  private final ChecklistResponseMapper mapper;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  OnboardingLifecycleService(
      ChecklistTemplateRepository templates,
      ChecklistRepository checklists,
      ChecklistItemRepository items,
      AssetFacade assets,
      IdentityFacade identity,
      OnboardingGuard guard,
      ChecklistResponseMapper mapper) {
    this.templates = templates;
    this.checklists = checklists;
    this.items = items;
    this.assets = assets;
    this.identity = identity;
    this.guard = guard;
    this.mapper = mapper;
  }

  /** Generates an onboarding checklist from the company's default active template (AC1). */
  @EventListener
  @Transactional
  public void on(EmployeeHired event) {
    if (checklists
        .findByEmployeeIdAndKindAndStatusNot(
            event.employeeId(), ChecklistKind.ONBOARDING, ChecklistStatus.CANCELLED)
        .isPresent()) {
      return;
    }
    Optional<ChecklistTemplate> template =
        templates.findByCompanyIdAndKindAndIsDefaultTrueAndActiveTrue(
            event.companyId(), ChecklistKind.ONBOARDING);
    if (template.isEmpty() || template.get().getItems().isEmpty()) {
      return;
    }
    Checklist checklist =
        checklists.save(
            new Checklist(
                event.groupId(),
                event.companyId(),
                event.employeeId(),
                template.get().getId(),
                ChecklistKind.ONBOARDING,
                event.hireDate()));
    List<ChecklistItem> created =
        materializeTemplateItems(checklist, template.get().getItems(), event.hireDate(), 0);
    items.saveAll(created);
  }

  /** Generates or updates the offboarding checklist and lists held assets for reclamation (AC3). */
  @EventListener
  @Transactional
  public void on(EmployeeLeavingRecorded event) {
    Optional<Checklist> existing =
        checklists.findByEmployeeIdAndKindAndStatusNot(
            event.employeeId(), ChecklistKind.OFFBOARDING, ChecklistStatus.CANCELLED);
    Optional<ChecklistTemplate> template =
        templates.findByCompanyIdAndKindAndIsDefaultTrueAndActiveTrue(
            event.companyId(), ChecklistKind.OFFBOARDING);
    if (existing.isPresent()) {
      updateOpenOffboarding(existing.get(), event.leavingOn(), template.orElse(null));
      return;
    }
    List<AssetFacade.HeldAsset> held = assets.heldBy(event.employeeId());
    List<TemplateItemSpec> templateSpecs =
        template.map(ChecklistTemplate::getItems).orElse(List.of());
    if (templateSpecs.isEmpty() && held.isEmpty()) {
      return;
    }
    Checklist checklist =
        checklists.save(
            new Checklist(
                event.groupId(),
                event.companyId(),
                event.employeeId(),
                template.map(ChecklistTemplate::getId).orElse(null),
                ChecklistKind.OFFBOARDING,
                event.leavingOn()));
    List<ChecklistItem> toSave =
        new ArrayList<>(materializeTemplateItems(checklist, templateSpecs, event.leavingOn(), 0));
    UUID assetRoleId = resolveAssetReturnRole(event.companyId(), template.orElse(null));
    toSave.addAll(buildAssetReturnItems(checklist, held, assetRoleId, toSave.size(), Set.of()));
    items.saveAll(toSave);
  }

  /** Cancels any open offboarding checklist when a leaving declaration is withdrawn. */
  @EventListener
  @Transactional
  public void on(EmployeeLeavingCancelled event) {
    checklists
        .findByEmployeeIdAndKindAndStatusNot(
            event.employeeId(), ChecklistKind.OFFBOARDING, ChecklistStatus.CANCELLED)
        .filter(c -> c.getStatus() == ChecklistStatus.OPEN)
        .ifPresent(Checklist::cancel);
  }

  /** Syncs any assets newly assigned to the employee into an open offboarding checklist. */
  @Transactional
  public ChecklistDetailResponse syncAssets(UUID checklistId) {
    Checklist checklist =
        checklists
            .findLockedById(checklistId)
            .orElseThrow(() ->
                new BusinessException(
                    OnboardingErrorCode.ONBOARDING_CHECKLIST_NOT_FOUND, "Checklist not found"));
    CallerAccess caller = guard.require(checklist.getCompanyId(), Action.UPDATE);
    if (checklist.getStatus() != ChecklistStatus.OPEN
        || checklist.getKind() != ChecklistKind.OFFBOARDING) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_CHECKLIST_NOT_OPEN,
          "Only an open offboarding checklist can sync assets");
    }
    ChecklistTemplate template =
        checklist.getTemplateId() == null
            ? null
            : templates.findById(checklist.getTemplateId()).orElse(null);
    List<ChecklistItem> current =
        appendMissingAssets(checklist, checklist.getReferenceDate(), template);
    return mapper.toDetail(caller, checklist, current);
  }

  private void updateOpenOffboarding(
      Checklist checklist, LocalDate newLeavingOn, ChecklistTemplate defaultTemplate) {
    if (checklist.getStatus() != ChecklistStatus.OPEN) {
      return;
    }
    checklist.updateReferenceDate(newLeavingOn);
    ChecklistTemplate template =
        checklist.getTemplateId() != null
            ? templates.findById(checklist.getTemplateId()).orElse(defaultTemplate)
            : defaultTemplate;
    List<ChecklistItem> existingItems =
        items.findByChecklistIdOrderByPositionAscIdAsc(checklist.getId());
    reschedulePendingItems(existingItems, newLeavingOn, template);
    appendMissingAssets(checklist, newLeavingOn, template);
  }

  private static void reschedulePendingItems(
      List<ChecklistItem> existingItems, LocalDate newLeavingOn, ChecklistTemplate template) {
    List<TemplateItemSpec> specs = template == null ? List.of() : template.getItems();
    for (ChecklistItem item : existingItems) {
      if (item.getStatus() != ChecklistItemStatus.PENDING) {
        continue;
      }
      if (item.getSourceKind() == ItemSourceKind.ASSET_RETURN) {
        item.reschedule(newLeavingOn);
      } else if (item.getSourceKind() == ItemSourceKind.TEMPLATE) {
        int offset = findOffset(specs, item.getPosition(), item.getTitle());
        item.reschedule(newLeavingOn.plusDays(offset));
      }
    }
  }

  private static int findOffset(List<TemplateItemSpec> specs, int position, String title) {
    if (position >= 0 && position < specs.size() && specs.get(position).title().equals(title)) {
      return specs.get(position).dueOffsetDays();
    }
    return specs.stream()
        .filter(s -> s.title().equals(title))
        .findFirst()
        .map(TemplateItemSpec::dueOffsetDays)
        .orElse(0);
  }

  private List<ChecklistItem> appendMissingAssets(
      Checklist checklist, LocalDate dueDate, ChecklistTemplate template) {
    List<ChecklistItem> existing =
        items.findByChecklistIdOrderByPositionAscIdAsc(checklist.getId());
    Set<UUID> trackedAssets = new HashSet<>();
    int maxPos = -1;
    for (ChecklistItem item : existing) {
      if (item.getAssetId() != null) {
        trackedAssets.add(item.getAssetId());
      }
      maxPos = Math.max(maxPos, item.getPosition());
    }
    List<AssetFacade.HeldAsset> held = assets.heldBy(checklist.getEmployeeId());
    UUID roleId = resolveAssetReturnRole(checklist.getCompanyId(), template);
    List<ChecklistItem> added =
        buildAssetReturnItems(checklist, held, roleId, maxPos + 1, trackedAssets);
    if (!added.isEmpty()) {
      items.saveAll(added);
      return items.findByChecklistIdOrderByPositionAscIdAsc(checklist.getId());
    }
    return existing;
  }

  private UUID resolveAssetReturnRole(UUID companyId, ChecklistTemplate template) {
    if (template != null && template.getAssetReturnRoleId() != null) {
      return template.getAssetReturnRoleId();
    }
    return identity
        .companyHrRoleId(companyId)
        .or(() -> identity.companyRoles(companyId).stream().findFirst().map(r -> r.id()))
        .orElseThrow(() ->
            new BusinessException(
                OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED,
                "No company role available for asset return"));
  }

  private static List<ChecklistItem> materializeTemplateItems(
      Checklist checklist, List<TemplateItemSpec> specs, LocalDate baseDate, int startPosition) {
    List<ChecklistItem> out = new ArrayList<>(specs.size());
    int pos = startPosition;
    for (TemplateItemSpec spec : specs) {
      LocalDate dueDate = baseDate.plusDays(spec.dueOffsetDays());
      ChecklistItem item =
          spec.assigneeKind() == AssigneeKind.ROLE
              ? ChecklistItem.forRole(
                  checklist.getGroupId(),
                  checklist.getCompanyId(),
                  checklist.getId(),
                  pos++,
                  ItemSourceKind.TEMPLATE,
                  spec.title(),
                  spec.description(),
                  spec.assigneeRoleId(),
                  null,
                  null,
                  dueDate)
              : ChecklistItem.forEmployee(
                  checklist.getGroupId(),
                  checklist.getCompanyId(),
                  checklist.getId(),
                  pos++,
                  ItemSourceKind.TEMPLATE,
                  spec.title(),
                  spec.description(),
                  spec.assigneeEmployeeId(),
                  null,
                  null,
                  dueDate);
      out.add(item);
    }
    return out;
  }

  private static List<ChecklistItem> buildAssetReturnItems(
      Checklist checklist,
      List<AssetFacade.HeldAsset> held,
      UUID roleId,
      int startPosition,
      Set<UUID> alreadyTracked) {
    List<ChecklistItem> out = new ArrayList<>();
    int pos = startPosition;
    for (AssetFacade.HeldAsset asset : held) {
      if (alreadyTracked.contains(asset.id())) {
        continue;
      }
      out.add(
          ChecklistItem.forRole(
              checklist.getGroupId(),
              checklist.getCompanyId(),
              checklist.getId(),
              pos++,
              ItemSourceKind.ASSET_RETURN,
              "Thu hồi " + asset.code() + " — " + asset.name(),
              null,
              roleId,
              asset.id(),
              asset.code(),
              checklist.getReferenceDate()));
    }
    return out;
  }
}
