package vn.hrmpig.onboarding.internal.service;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.ChecklistStatus;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;
import vn.hrmpig.onboarding.internal.entity.ChecklistItem;
import vn.hrmpig.onboarding.internal.entity.ItemSourceKind;
import vn.hrmpig.onboarding.internal.entity.TemplateItemSpec;
import vn.hrmpig.shared.BusinessException;

/** Pure unit tests for onboarding template & checklist business rules (US-46, US-47, BR-37). */
class OnboardingRulesTest {

  private static final UUID GROUP = UUID.randomUUID();
  private static final UUID COMPANY = UUID.randomUUID();
  private static final UUID CHECKLIST = UUID.randomUUID();
  private static final UUID ROLE = UUID.randomUUID();
  private static final UUID EMP = UUID.randomUUID();

  @Test
  void requiresAssigneeOnTemplateItem() {
    TemplateItemSpec missingKind =
        new TemplateItemSpec(UUID.randomUUID(), "Cấp laptop", null, null, null, null, 0);
    TemplateItemSpec roleMissingId =
        new TemplateItemSpec(
            UUID.randomUUID(), "Cấp laptop", null, AssigneeKind.ROLE, null, null, 0);
    TemplateItemSpec empMissingId =
        new TemplateItemSpec(
            UUID.randomUUID(), "Cấp laptop", null, AssigneeKind.EMPLOYEE, null, null, 0);
    TemplateItemSpec validRole =
        new TemplateItemSpec(
            UUID.randomUUID(), "Cấp laptop", null, AssigneeKind.ROLE, ROLE, null, 0);

    assertThatThrownBy(() -> OnboardingRules.validateTemplateItems(List.of(missingKind)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED);

    assertThatThrownBy(() -> OnboardingRules.validateTemplateItems(List.of(roleMissingId)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED);

    assertThatThrownBy(() -> OnboardingRules.validateTemplateItems(List.of(empMissingId)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED);

    assertThatNoException()
        .isThrownBy(() -> OnboardingRules.validateTemplateItems(List.of(validRole)));
  }

  @Test
  void blocksCloseWhenPendingItemExists() {
    ChecklistItem pending =
        ChecklistItem.forRole(
            GROUP,
            COMPANY,
            CHECKLIST,
            0,
            ItemSourceKind.ASSET_RETURN,
            "Thu hồi LT-001",
            null,
            ROLE,
            UUID.randomUUID(),
            "LT-001",
            LocalDate.of(2027, 4, 30));

    assertThatThrownBy(() -> OnboardingRules.ensureClosable(ChecklistStatus.OPEN, List.of(pending)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OnboardingErrorCode.ONBOARDING_INCOMPLETE_ITEMS);
  }

  @Test
  void allowsCloseWhenDoneOrSkippedWithReason() {
    ChecklistItem done =
        ChecklistItem.forRole(
            GROUP,
            COMPANY,
            CHECKLIST,
            0,
            ItemSourceKind.TEMPLATE,
            "Xoá email",
            null,
            ROLE,
            null,
            null,
            LocalDate.of(2027, 4, 30));
    done.markDone(UUID.randomUUID(), "hr@hrm.local", java.time.Instant.now(), null);

    ChecklistItem skipped =
        ChecklistItem.forEmployee(
            GROUP,
            COMPANY,
            CHECKLIST,
            1,
            ItemSourceKind.ASSET_RETURN,
            "Thu hồi LT-001",
            null,
            EMP,
            UUID.randomUUID(),
            "LT-001",
            LocalDate.of(2027, 4, 30));
    skipped.markSkipped(
        UUID.randomUUID(), "hr@hrm.local", java.time.Instant.now(), "Mất, đã bồi thường");

    assertThatNoException()
        .isThrownBy(
            () -> OnboardingRules.ensureClosable(ChecklistStatus.OPEN, List.of(done, skipped)));

    assertThatThrownBy(
            () -> OnboardingRules.ensureClosable(ChecklistStatus.CLOSED, List.of(done, skipped)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OnboardingErrorCode.ONBOARDING_CHECKLIST_NOT_OPEN);

    assertThatNoException().isThrownBy(() -> ChecklistKind.valueOf("OFFBOARDING"));
  }
}
