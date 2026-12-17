package vn.hrmpig.correspondence.internal.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.correspondence.CorrespondenceFacade;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceAssignmentRepository;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceLetterRepository;

/** Delegates {@link CorrespondenceFacade} to correspondence repositories. */
@Service
class CorrespondenceFacadeImpl implements CorrespondenceFacade {

  private final CorrespondenceAssignmentRepository assignments;
  private final CorrespondenceLetterRepository letters;

  CorrespondenceFacadeImpl(
      CorrespondenceAssignmentRepository assignments, CorrespondenceLetterRepository letters) {
    this.assignments = assignments;
    this.letters = letters;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<NotificationAssignmentInfo> notificationAssignmentInfo(UUID assignmentId) {
    return assignments
        .findById(assignmentId)
        .flatMap(assignment ->
            letters
                .findById(assignment.getLetterId())
                .map(letter ->
                    new NotificationAssignmentInfo(
                        letter.getId(),
                        assignment.getId(),
                        letter.getCompanyId(),
                        letter.getFormattedNumber(),
                        letter.getSubject(),
                        assignment.getInstruction(),
                        assignment.getDueDate(),
                        assignment.getAssignedByName())));
  }
}
