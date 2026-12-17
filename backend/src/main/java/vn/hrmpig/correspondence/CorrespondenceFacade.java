package vn.hrmpig.correspondence;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** Public API of the correspondence module, primarily for notification rendering (ADR-0010). */
public interface CorrespondenceFacade {

  /**
   * Reads assignment and letter summary needed by {@code notification} listeners.
   *
   * @param assignmentId assignment id
   * @return assignment summary when visible to the active tenant, else empty
   */
  Optional<NotificationAssignmentInfo> notificationAssignmentInfo(UUID assignmentId);

  /** Assignment metadata used to compose in-app and e-mail notifications. */
  record NotificationAssignmentInfo(
      UUID letterId,
      UUID assignmentId,
      UUID companyId,
      String formattedNumber,
      String subject,
      String instruction,
      LocalDate dueDate,
      String assignedByName) {}
}
