package vn.hrmpig.correspondence.internal.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import vn.hrmpig.correspondence.LetterStatus;
import vn.hrmpig.correspondence.internal.entity.AssignmentStatus;

/** Pure correspondence domain rules (BR-34, BR-35, Question 1–4). */
public final class CorrespondenceRules {

  /** Standard business timezone for Vietnam overdue scans and register years. */
  public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  /** Maximum attachment size in bytes (20 MB). */
  public static final int MAX_ATTACHMENT_BYTES = 20 * 1024 * 1024;

  /** Accepted MIME types for official scanned correspondence (PDF, JPG, PNG). */
  public static final Set<String> SCAN_CONTENT_TYPES =
      Set.of("application/pdf", "image/jpeg", "image/png");

  /** Accepted MIME types for outgoing draft attachments (PDF, JPG, PNG, DOC, DOCX). */
  public static final Set<String> DRAFT_CONTENT_TYPES =
      Set.of(
          "application/pdf",
          "image/jpeg",
          "image/png",
          "application/msword",
          "application/vnd.openxmlformats-officedocument.wordprocessingml.document");

  private static final int MIN_YEAR = 2000;
  private static final int MAX_YEAR = 2100;

  private CorrespondenceRules() {}

  /**
   * Formats sequential number per Question 1: {@code <number>/<year>} or {@code
   * <number>/<year>/<code>} when the register defines a non-blank code.
   */
  public static String formatNumber(int number, int year, String registerCode) {
    String cleanCode = trimToNull(registerCode);
    String base = number + "/" + year;
    return cleanCode == null ? base : base + "/" + cleanCode;
  }

  /** Whether incoming letter metadata/scan may be updated (Question 3: until COMPLETED). */
  public static boolean canEditIncoming(LetterStatus status) {
    return status == LetterStatus.NEW || status == LetterStatus.IN_PROGRESS;
  }

  /** Whether an incoming letter can receive new handling assignments. */
  public static boolean canAssignIncoming(LetterStatus status) {
    return status == LetterStatus.NEW || status == LetterStatus.IN_PROGRESS;
  }

  /** Whether an outgoing letter draft may be edited (only in DRAFT). */
  public static boolean canEditOutgoing(LetterStatus status) {
    return status == LetterStatus.DRAFT;
  }

  /** Whether an outgoing letter may be submitted for workflow approval. */
  public static boolean canSubmitOutgoing(LetterStatus status) {
    return status == LetterStatus.DRAFT;
  }

  /** Whether an outgoing letter may be cancelled (DRAFT) or withdrawn from approval. */
  public static boolean canCancelOutgoing(LetterStatus status) {
    return status == LetterStatus.DRAFT || status == LetterStatus.PENDING_APPROVAL;
  }

  /** Whether a numbered outgoing letter may be published with a signed scan. */
  public static boolean canPublishOutgoing(LetterStatus status) {
    return status == LetterStatus.NUMBERED;
  }

  /** Whether an assignment is overdue as of {@code today} (AC3: {@code dueDate < today}). */
  public static boolean isOverdue(AssignmentStatus status, LocalDate dueDate, LocalDate today) {
    return status == AssignmentStatus.PENDING && dueDate != null && dueDate.isBefore(today);
  }

  /** Whether {@code year} lies within the valid register range [2000, 2100]. */
  public static boolean isValidYear(int year) {
    return year >= MIN_YEAR && year <= MAX_YEAR;
  }

  /** Strips whitespace and converts blank strings to {@code null}. */
  public static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.strip();
    return trimmed.isEmpty() ? null : trimmed;
  }
}
