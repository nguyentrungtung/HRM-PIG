package vn.hrmpig.onboarding.internal.service;

import java.util.List;
import java.util.Map;
import vn.hrmpig.onboarding.ChecklistStatus;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;
import vn.hrmpig.onboarding.internal.entity.ChecklistItem;
import vn.hrmpig.onboarding.internal.entity.ChecklistItemStatus;
import vn.hrmpig.onboarding.internal.entity.TemplateItemSpec;
import vn.hrmpig.shared.BusinessException;

/** Pure validation and state rules for onboarding templates and checklists (BR-37). */
final class OnboardingRules {

  static final int MAX_ITEMS = 100;
  static final int MIN_OFFSET_DAYS = -365;
  static final int MAX_OFFSET_DAYS = 365;
  static final int MAX_REASON_LENGTH = 500;

  private OnboardingRules() {}

  /** Validates every template item (non-empty list, title, bounds, and required assignee). */
  static void validateTemplateItems(List<TemplateItemSpec> items) {
    if (items == null || items.isEmpty() || items.size() > MAX_ITEMS) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_TEMPLATE_INVALID,
          "Template must have between 1 and " + MAX_ITEMS + " items");
    }
    for (int i = 0; i < items.size(); i++) {
      validateTemplateItem(i + 1, items.get(i));
    }
  }

  private static void validateTemplateItem(int position, TemplateItemSpec item) {
    if (item.title() == null || item.title().isBlank() || item.title().trim().length() > 200) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_TEMPLATE_INVALID,
          "Item #" + position + " title is invalid");
    }
    if (item.dueOffsetDays() < MIN_OFFSET_DAYS || item.dueOffsetDays() > MAX_OFFSET_DAYS) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_TEMPLATE_INVALID,
          "Item #" + position + " dueOffsetDays must be between -365 and 365");
    }
    validateAssignee(item.assigneeKind(), item.assigneeRoleId(), item.assigneeEmployeeId());
  }

  /** Validates assignee fields for a template or manual checklist item (AC2). */
  static void validateAssignee(AssigneeKind kind, Object roleId, Object employeeId) {
    if (kind == null) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED, "Assignee kind is required");
    }
    boolean valid =
        switch (kind) {
          case ROLE -> roleId != null && employeeId == null;
          case EMPLOYEE -> employeeId != null && roleId == null;
        };
    if (!valid) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED,
          "Assignee does not match assigneeKind " + kind);
    }
  }

  /** Ensures a checklist can be closed (status OPEN and no pending/unreasoned skipped items). */
  static void ensureClosable(ChecklistStatus status, List<ChecklistItem> items) {
    if (status != ChecklistStatus.OPEN) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_CHECKLIST_NOT_OPEN, "Checklist is already " + status);
    }
    List<String> incomplete =
        items.stream()
            .filter(item ->
                item.getStatus() == ChecklistItemStatus.PENDING
                    || (item.getStatus() == ChecklistItemStatus.SKIPPED
                        && (item.getSkipReason() == null || item.getSkipReason().isBlank())))
            .map(ChecklistItem::getTitle)
            .toList();
    if (!incomplete.isEmpty()) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_INCOMPLETE_ITEMS,
          "Checklist still has incomplete items",
          Map.of("pendingCount", incomplete.size(), "pendingTitles", incomplete));
    }
  }

  /** Normalizes and validates a non-blank skip reason (AC5). */
  static String requireSkipReason(String reason) {
    if (reason == null || reason.isBlank()) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_SKIP_REASON_REQUIRED, "Skip reason is required");
    }
    String trimmed = reason.strip();
    if (trimmed.length() > MAX_REASON_LENGTH) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_SKIP_REASON_REQUIRED,
          "Skip reason exceeds " + MAX_REASON_LENGTH + " characters");
    }
    return trimmed;
  }
}
