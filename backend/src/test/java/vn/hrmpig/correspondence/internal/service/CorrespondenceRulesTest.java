package vn.hrmpig.correspondence.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import vn.hrmpig.correspondence.LetterStatus;
import vn.hrmpig.correspondence.internal.entity.AssignmentStatus;

/** Unit tests for pure correspondence domain rules (TC-08, state guards, formatting, overdue). */
class CorrespondenceRulesTest {

  @Test
  void validatesRegisterAndLetterConstraints() {
    assertThat(CorrespondenceRules.formatNumber(16, 2027, null)).isEqualTo("16/2027");
    assertThat(CorrespondenceRules.formatNumber(16, 2027, "   ")).isEqualTo("16/2027");
    assertThat(CorrespondenceRules.formatNumber(42, 2027, "CV-CTY")).isEqualTo("42/2027/CV-CTY");
    assertThat(CorrespondenceRules.formatNumber(42, 2027, " CV-CTY ")).isEqualTo("42/2027/CV-CTY");

    assertThat(CorrespondenceRules.isValidYear(1999)).isFalse();
    assertThat(CorrespondenceRules.isValidYear(2000)).isTrue();
    assertThat(CorrespondenceRules.isValidYear(2100)).isTrue();
    assertThat(CorrespondenceRules.isValidYear(2101)).isFalse();

    assertThat(CorrespondenceRules.trimToNull(null)).isNull();
    assertThat(CorrespondenceRules.trimToNull("   \t\n ")).isNull();
    assertThat(CorrespondenceRules.trimToNull("  abc  ")).isEqualTo("abc");

    assertThat(CorrespondenceRules.SCAN_CONTENT_TYPES)
        .containsExactlyInAnyOrder("application/pdf", "image/jpeg", "image/png");
    assertThat(CorrespondenceRules.DRAFT_CONTENT_TYPES)
        .contains(
            "application/pdf",
            "image/jpeg",
            "image/png",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    assertThat(CorrespondenceRules.MAX_ATTACHMENT_BYTES).isEqualTo(20 * 1024 * 1024);
  }

  @Test
  void enforcesLetterLifecycleStateRules() {
    assertThat(CorrespondenceRules.canEditIncoming(LetterStatus.NEW)).isTrue();
    assertThat(CorrespondenceRules.canEditIncoming(LetterStatus.IN_PROGRESS)).isTrue();
    assertThat(CorrespondenceRules.canEditIncoming(LetterStatus.COMPLETED)).isFalse();

    assertThat(CorrespondenceRules.canAssignIncoming(LetterStatus.NEW)).isTrue();
    assertThat(CorrespondenceRules.canAssignIncoming(LetterStatus.IN_PROGRESS)).isTrue();
    assertThat(CorrespondenceRules.canAssignIncoming(LetterStatus.COMPLETED)).isFalse();

    assertThat(CorrespondenceRules.canEditOutgoing(LetterStatus.DRAFT)).isTrue();
    assertThat(CorrespondenceRules.canEditOutgoing(LetterStatus.PENDING_APPROVAL)).isFalse();
    assertThat(CorrespondenceRules.canEditOutgoing(LetterStatus.NUMBERED)).isFalse();
    assertThat(CorrespondenceRules.canEditOutgoing(LetterStatus.PUBLISHED)).isFalse();
    assertThat(CorrespondenceRules.canEditOutgoing(LetterStatus.CANCELLED)).isFalse();

    assertThat(CorrespondenceRules.canSubmitOutgoing(LetterStatus.DRAFT)).isTrue();
    assertThat(CorrespondenceRules.canSubmitOutgoing(LetterStatus.NUMBERED)).isFalse();

    assertThat(CorrespondenceRules.canCancelOutgoing(LetterStatus.DRAFT)).isTrue();
    assertThat(CorrespondenceRules.canCancelOutgoing(LetterStatus.PENDING_APPROVAL)).isTrue();
    assertThat(CorrespondenceRules.canCancelOutgoing(LetterStatus.NUMBERED)).isFalse();
    assertThat(CorrespondenceRules.canCancelOutgoing(LetterStatus.PUBLISHED)).isFalse();

    assertThat(CorrespondenceRules.canPublishOutgoing(LetterStatus.NUMBERED)).isTrue();
    assertThat(CorrespondenceRules.canPublishOutgoing(LetterStatus.DRAFT)).isFalse();
    assertThat(CorrespondenceRules.canPublishOutgoing(LetterStatus.PUBLISHED)).isFalse();
  }

  @Test
  void detectsOverduePendingAssignmentsStrictlyBeforeToday() {
    LocalDate today = LocalDate.of(2027, 3, 21);

    assertThat(
            CorrespondenceRules.isOverdue(
                AssignmentStatus.PENDING, LocalDate.of(2027, 3, 20), today))
        .isTrue();
    assertThat(
            CorrespondenceRules.isOverdue(
                AssignmentStatus.PENDING, LocalDate.of(2027, 3, 21), today))
        .isFalse();
    assertThat(
            CorrespondenceRules.isOverdue(
                AssignmentStatus.COMPLETED, LocalDate.of(2027, 3, 20), today))
        .isFalse();
    assertThat(CorrespondenceRules.isOverdue(AssignmentStatus.PENDING, null, today)).isFalse();
  }
}
