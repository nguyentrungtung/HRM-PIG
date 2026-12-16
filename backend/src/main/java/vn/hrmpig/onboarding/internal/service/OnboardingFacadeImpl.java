package vn.hrmpig.onboarding.internal.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.ChecklistStatus;
import vn.hrmpig.onboarding.OnboardingFacade;
import vn.hrmpig.onboarding.internal.entity.Checklist;
import vn.hrmpig.onboarding.internal.entity.ChecklistItem;
import vn.hrmpig.onboarding.internal.repository.ChecklistItemRepository;
import vn.hrmpig.onboarding.internal.repository.ChecklistRepository;

/** Public query implementation of {@link OnboardingFacade}. */
@Service
class OnboardingFacadeImpl implements OnboardingFacade {

  private final ChecklistRepository checklists;
  private final ChecklistItemRepository items;

  OnboardingFacadeImpl(ChecklistRepository checklists, ChecklistItemRepository items) {
    this.checklists = checklists;
    this.items = items;
  }

  @Override
  @Transactional(readOnly = true)
  public List<ChecklistSummary> listForEmployee(UUID employeeId) {
    List<Checklist> found =
        checklists.findByEmployeeIdAndStatusNotOrderByCreatedAtDesc(
            employeeId, ChecklistStatus.CANCELLED);
    if (found.isEmpty()) {
      return List.of();
    }
    Map<UUID, List<ChecklistItem>> byChecklist =
        items
            .findByChecklistIdInOrderByPositionAscIdAsc(
                found.stream().map(Checklist::getId).toList())
            .stream()
            .collect(Collectors.groupingBy(ChecklistItem::getChecklistId));
    return found.stream()
        .map(c -> {
          List<ChecklistItem> rows = byChecklist.getOrDefault(c.getId(), List.of());
          return new ChecklistSummary(
              c.getId(),
              c.getKind(),
              c.getStatus(),
              rows.size(),
              ChecklistResponseMapper.countResolved(rows));
        })
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<ChecklistSummary> offboardingForEmployee(UUID employeeId) {
    return checklists
        .findByEmployeeIdAndKindAndStatusNot(
            employeeId, ChecklistKind.OFFBOARDING, ChecklistStatus.CANCELLED)
        .map(c -> {
          List<ChecklistItem> rows = items.findByChecklistIdOrderByPositionAscIdAsc(c.getId());
          return new ChecklistSummary(
              c.getId(),
              c.getKind(),
              c.getStatus(),
              rows.size(),
              ChecklistResponseMapper.countResolved(rows));
        });
  }
}
