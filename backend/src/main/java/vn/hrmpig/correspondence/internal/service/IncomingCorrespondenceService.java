package vn.hrmpig.correspondence.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.correspondence.CorrespondenceAssigned;
import vn.hrmpig.correspondence.LetterDirection;
import vn.hrmpig.correspondence.internal.dto.AssignLetterRequest;
import vn.hrmpig.correspondence.internal.dto.AttachmentKind;
import vn.hrmpig.correspondence.internal.dto.CompleteAssignmentRequest;
import vn.hrmpig.correspondence.internal.dto.IncomingLetterDetailResponse;
import vn.hrmpig.correspondence.internal.dto.RegisterIncomingRequest;
import vn.hrmpig.correspondence.internal.dto.UpdateIncomingRequest;
import vn.hrmpig.correspondence.internal.entity.AssignmentStatus;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceAssignment;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceLetter;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceRegister;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceAssignmentRepository;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceLetterRepository;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceRegisterRepository;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/** Handles incoming correspondence registration, metadata updates, assignments, and completion. */
@Service
public class IncomingCorrespondenceService {

  private final CorrespondenceLetterRepository letters;
  private final CorrespondenceRegisterRepository registers;
  private final CorrespondenceAssignmentRepository assignments;
  private final CorrespondenceRegisterService registerService;
  private final CorrespondenceAttachmentService attachmentService;
  private final CorrespondenceGuard guard;
  private final CorrespondenceAudit audit;
  private final EmployeeFacade employees;
  private final OrganizationFacade orgs;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  IncomingCorrespondenceService(
      CorrespondenceLetterRepository letters,
      CorrespondenceRegisterRepository registers,
      CorrespondenceAssignmentRepository assignments,
      CorrespondenceRegisterService registerService,
      CorrespondenceAttachmentService attachmentService,
      CorrespondenceGuard guard,
      CorrespondenceAudit audit,
      EmployeeFacade employees,
      OrganizationFacade orgs,
      ApplicationEventPublisher events,
      Clock clock) {
    this.letters = letters;
    this.registers = registers;
    this.assignments = assignments;
    this.registerService = registerService;
    this.attachmentService = attachmentService;
    this.guard = guard;
    this.audit = audit;
    this.employees = employees;
    this.orgs = orgs;
    this.events = events;
    this.clock = clock;
  }

  /**
   * Registers an incoming letter and assigns its sequential arrival number under row lock (AC1).
   */
  @Transactional
  public IncomingLetterDetailResponse registerIncoming(
      UUID companyId, RegisterIncomingRequest request) {
    checkCompany(companyId);
    CallerAccess caller = guard.requireCompanyScope(companyId, Action.CREATE);
    CorrespondenceRegister register =
        registerService.lockForDirection(companyId, request.registerId(), LetterDirection.INCOMING);
    AttachmentFacade.StoredAttachment scan =
        attachmentService.requireValid(companyId, request.scanAttachmentId(), AttachmentKind.SCAN);
    int number = register.nextNumber();
    registers.saveAndFlush(register);
    String formatted =
        CorrespondenceRules.formatNumber(number, register.getYear(), register.getCode());
    CorrespondenceLetter.IncomingSpec spec =
        new CorrespondenceLetter.IncomingSpec(
            request.originalNumber().strip(),
            request.documentDate(),
            request.receivedDate(),
            request.sender().strip(),
            request.subject().strip(),
            CorrespondenceRules.trimToNull(request.content()),
            scan == null ? null : scan.id(),
            scan == null ? null : scan.originalName());
    CorrespondenceLetter saved =
        letters.saveAndFlush(
            CorrespondenceLetter.incoming(
                orgs.groupId(),
                companyId,
                register.getId(),
                spec,
                new CorrespondenceLetter.NumberInfo(register.getYear(), number, formatted)));
    audit.letter(
        companyId,
        caller,
        AuditAction.CREATE,
        saved.getId(),
        "registerId",
        "number",
        "originalNumber",
        "subject");
    return CorrespondenceMapper.toIncomingDetail(saved, register.getName(), List.of(), today());
  }

  /** Updates incoming letter metadata/scan before {@code COMPLETED}; number/register stay fixed. */
  @Transactional
  public IncomingLetterDetailResponse update(UUID id, UpdateIncomingRequest request) {
    CorrespondenceLetter letter = lockIncoming(id);
    final CallerAccess caller = guard.requireCompanyScope(letter.getCompanyId(), Action.UPDATE);
    StaleEdits.check(request.version(), letter.getVersion());
    if (!CorrespondenceRules.canEditIncoming(letter.getStatus())) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_INVALID_STATE,
          "Completed incoming letters cannot be modified");
    }
    AttachmentFacade.StoredAttachment scan =
        attachmentService.requireValid(
            letter.getCompanyId(), request.scanAttachmentId(), AttachmentKind.SCAN);
    letter.updateIncomingMetadata(
        new CorrespondenceLetter.IncomingSpec(
            request.originalNumber().strip(),
            request.documentDate(),
            request.receivedDate(),
            request.sender().strip(),
            request.subject().strip(),
            CorrespondenceRules.trimToNull(request.content()),
            scan == null ? null : scan.id(),
            scan == null ? null : scan.originalName()));
    CorrespondenceLetter saved = letters.saveAndFlush(letter);
    audit.letter(
        saved.getCompanyId(),
        caller,
        AuditAction.UPDATE,
        saved.getId(),
        "originalNumber",
        "sender",
        "subject",
        "scanAttachmentId");
    List<CorrespondenceAssignment> letterAssignments =
        assignments.findByLetterIdOrderByPositionAsc(saved.getId());
    return CorrespondenceMapper.toIncomingDetail(
        saved, registerName(saved.getRegisterId()), letterAssignments, today());
  }

  /** Assigns an incoming letter to a working employee with instruction and due date (AC2). */
  @Transactional
  public IncomingLetterDetailResponse assign(UUID id, AssignLetterRequest request) {
    CorrespondenceLetter letter = lockIncoming(id);
    CallerAccess caller = guard.require(letter.getCompanyId(), Action.UPDATE);
    if (request.version() != null) {
      StaleEdits.check(request.version(), letter.getVersion());
    }
    if (!CorrespondenceRules.canAssignIncoming(letter.getStatus())) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_INVALID_STATE,
          "Completed incoming letters cannot be assigned");
    }
    List<CorrespondenceAssignment> existingAssignments =
        assignments.findByLetterIdOrderByPositionAsc(letter.getId());
    guard.checkAssignIncoming(caller, letter, existingAssignments);
    EmployeeProfile assignee =
        employees
            .profile(request.assigneeEmployeeId())
            .filter(EmployeeProfile::working)
            .filter(p -> p.companyId().equals(letter.getCompanyId()))
            .filter(p -> p.accountId() != null)
            .orElseThrow(() ->
                new BusinessException(
                    CorrespondenceErrorCode.COR_INVALID_ASSIGNEE,
                    "Assignee must be a working employee of the company with an account"));
    if (!caller.reaches(letter.getCompanyId(), assignee.unitId(), assignee.accountId())) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "Assignee is outside caller data scope");
    }
    int nextPos = assignments.maxPosition(letter.getId()) + 1;
    CorrespondenceAssignment assignment =
        assignments.saveAndFlush(
            new CorrespondenceAssignment(
                letter.getGroupId(),
                letter.getCompanyId(),
                new CorrespondenceAssignment.AssignmentActors(
                    caller.accountId(),
                    actorName(caller),
                    assignee.id(),
                    assignee.accountId(),
                    assignee.unitId(),
                    assignee.fullName()),
                new CorrespondenceAssignment.AssignmentSpec(
                    letter.getId(), nextPos, request.instruction().strip(), request.dueDate())));
    letter.markInProgress();
    CorrespondenceLetter saved = letters.saveAndFlush(letter);
    events.publishEvent(
        new CorrespondenceAssigned(
            saved.getId(), assignment.getId(), saved.getCompanyId(), assignee.accountId()));
    audit.letter(
        saved.getCompanyId(), caller, AuditAction.UPDATE, saved.getId(), "assignments", "status");
    List<CorrespondenceAssignment> letterAssignments =
        assignments.findByLetterIdOrderByPositionAsc(saved.getId());
    return CorrespondenceMapper.toIncomingDetail(
        saved, registerName(saved.getRegisterId()), letterAssignments, today());
  }

  /** Completes one assignment turn and closes the incoming letter when no pending turns remain. */
  @Transactional
  public IncomingLetterDetailResponse completeAssignment(
      UUID letterId, UUID assignmentId, CompleteAssignmentRequest request) {
    CorrespondenceLetter letter = lockIncoming(letterId);
    CorrespondenceAssignment assignment =
        assignments
            .findById(assignmentId)
            .filter(a -> a.getLetterId().equals(letterId))
            .orElseThrow(() ->
                new BusinessException(
                    CorrespondenceErrorCode.COR_ASSIGNMENT_NOT_FOUND, "Assignment not found"));
    CallerAccess caller = guard.requireCompleteAssignment(letter.getCompanyId(), assignment);
    if (assignment.getStatus() != AssignmentStatus.PENDING) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_INVALID_STATE, "Assignment is already completed");
    }
    String resultNote =
        request == null ? null : CorrespondenceRules.trimToNull(request.resultNote());
    assignment.complete(caller.accountId(), resultNote, clock.instant());
    assignments.saveAndFlush(assignment);
    if (!assignments.existsByLetterIdAndStatus(letterId, AssignmentStatus.PENDING)) {
      letter.markCompleted();
      letter = letters.saveAndFlush(letter);
    }
    audit.letter(
        letter.getCompanyId(),
        caller,
        AuditAction.UPDATE,
        letter.getId(),
        "assignmentStatus",
        "status");
    List<CorrespondenceAssignment> letterAssignments =
        assignments.findByLetterIdOrderByPositionAsc(letter.getId());
    return CorrespondenceMapper.toIncomingDetail(
        letter, registerName(letter.getRegisterId()), letterAssignments, today());
  }

  private CorrespondenceLetter lockIncoming(UUID id) {
    return letters
        .findForUpdateById(id)
        .filter(l -> l.getDirection() == LetterDirection.INCOMING)
        .orElseThrow(() ->
            new BusinessException(
                CorrespondenceErrorCode.COR_LETTER_NOT_FOUND, "Letter not found"));
  }

  private String registerName(UUID registerId) {
    return registers.findById(registerId).map(CorrespondenceRegister::getName).orElse("");
  }

  private String actorName(CallerAccess caller) {
    return employees
        .profileByAccount(caller.accountId())
        .map(EmployeeProfile::fullName)
        .orElse(caller.email());
  }

  private void checkCompany(UUID companyId) {
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }

  private LocalDate today() {
    return clock.instant().atZone(CorrespondenceRules.VN_ZONE).toLocalDate();
  }
}
