package vn.hrmpig.correspondence.internal.service;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.correspondence.LetterDirection;
import vn.hrmpig.correspondence.LetterStatus;
import vn.hrmpig.correspondence.internal.dto.AttachmentKind;
import vn.hrmpig.correspondence.internal.dto.CreateOutgoingDraftRequest;
import vn.hrmpig.correspondence.internal.dto.OutgoingActionRequest;
import vn.hrmpig.correspondence.internal.dto.OutgoingLetterDetailResponse;
import vn.hrmpig.correspondence.internal.dto.PublishOutgoingRequest;
import vn.hrmpig.correspondence.internal.dto.UpdateOutgoingDraftRequest;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceLetter;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceRegister;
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
import vn.hrmpig.workflow.RequestDecided;
import vn.hrmpig.workflow.WorkflowFacade;

/** Outgoing letter lifecycle: draft, submit, workflow numbering on approval, cancel, publish. */
@Service
public class OutgoingCorrespondenceService {

  static final String TEMPLATE_OUTGOING_LETTER = "OUTGOING_LETTER";

  private final CorrespondenceLetterRepository letters;
  private final CorrespondenceRegisterRepository registers;
  private final CorrespondenceRegisterService registerService;
  private final CorrespondenceAttachmentService attachmentService;
  private final CorrespondenceGuard guard;
  private final CorrespondenceAudit audit;
  private final EmployeeFacade employees;
  private final OrganizationFacade orgs;
  private final WorkflowFacade workflow;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  OutgoingCorrespondenceService(
      CorrespondenceLetterRepository letters,
      CorrespondenceRegisterRepository registers,
      CorrespondenceRegisterService registerService,
      CorrespondenceAttachmentService attachmentService,
      CorrespondenceGuard guard,
      CorrespondenceAudit audit,
      EmployeeFacade employees,
      OrganizationFacade orgs,
      WorkflowFacade workflow,
      Clock clock) {
    this.letters = letters;
    this.registers = registers;
    this.registerService = registerService;
    this.attachmentService = attachmentService;
    this.guard = guard;
    this.audit = audit;
    this.employees = employees;
    this.orgs = orgs;
    this.workflow = workflow;
    this.clock = clock;
  }

  /** Creates a new outgoing correspondence draft without assigning a number (BR-35). */
  @Transactional
  public OutgoingLetterDetailResponse createDraft(
      UUID companyId, CreateOutgoingDraftRequest request) {
    checkCompany(companyId);
    CallerAccess caller = guard.require(companyId, Action.CREATE);
    EmployeeProfile author =
        employees
            .profileByAccount(caller.accountId())
            .filter(EmployeeProfile::working)
            .filter(p -> p.companyId().equals(companyId))
            .filter(p -> p.accountId() != null)
            .orElseThrow(() ->
                new BusinessException(
                    CorrespondenceErrorCode.COR_INVALID_AUTHOR,
                    "Author must be a working employee of the company"));
    CorrespondenceRegister register =
        registerService.requireValidForDirection(
            companyId, request.registerId(), LetterDirection.OUTGOING);
    AttachmentFacade.StoredAttachment draftFile =
        attachmentService.requireValid(
            companyId, request.draftAttachmentId(), AttachmentKind.DRAFT);
    CorrespondenceLetter letter =
        letters.saveAndFlush(
            CorrespondenceLetter.outgoingDraft(
                orgs.groupId(),
                companyId,
                register.getId(),
                register.getYear(),
                new CorrespondenceLetter.OutgoingDraftSpec(
                    request.subject().strip(),
                    CorrespondenceRules.trimToNull(request.content()),
                    request.recipient().strip(),
                    draftFile == null ? null : draftFile.id(),
                    draftFile == null ? null : draftFile.originalName()),
                new CorrespondenceLetter.AuthorInfo(
                    author.id(), author.accountId(), author.unitId(), author.fullName())));
    audit.letter(companyId, caller, AuditAction.CREATE, letter.getId(), "registerId", "subject");
    return CorrespondenceMapper.toOutgoingDetail(letter, register.getName(), List.of());
  }

  /** Updates an outgoing draft; forbidden once submitted or numbered (Question 3). */
  @Transactional
  public OutgoingLetterDetailResponse updateDraft(UUID id, UpdateOutgoingDraftRequest request) {
    CorrespondenceLetter letter = lockOutgoing(id);
    final CallerAccess caller = guard.requireEditOutgoing(letter);
    StaleEdits.check(request.version(), letter.getVersion());
    if (!CorrespondenceRules.canEditOutgoing(letter.getStatus())) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_INVALID_STATE, "Only DRAFT outgoing letters can be edited");
    }
    AttachmentFacade.StoredAttachment draftFile =
        attachmentService.requireValid(
            letter.getCompanyId(), request.draftAttachmentId(), AttachmentKind.DRAFT);
    letter.updateOutgoingDraft(
        new CorrespondenceLetter.OutgoingDraftSpec(
            request.subject().strip(),
            CorrespondenceRules.trimToNull(request.content()),
            request.recipient().strip(),
            draftFile == null ? null : draftFile.id(),
            draftFile == null ? null : draftFile.originalName()));
    CorrespondenceLetter saved = letters.saveAndFlush(letter);
    audit.letter(
        saved.getCompanyId(),
        caller,
        AuditAction.UPDATE,
        saved.getId(),
        "subject",
        "recipient",
        "draftAttachmentId");
    return toDetail(saved);
  }

  /** Submits (or resubmits) a draft to the configured {@code OUTGOING_LETTER} approval route. */
  @Transactional
  public OutgoingLetterDetailResponse submit(UUID id, OutgoingActionRequest request) {
    CorrespondenceLetter letter = lockOutgoing(id);
    final CallerAccess caller = guard.requireEditOutgoing(letter);
    if (request != null && request.version() != null) {
      StaleEdits.check(request.version(), letter.getVersion());
    }
    if (!CorrespondenceRules.canSubmitOutgoing(letter.getStatus())) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_INVALID_STATE,
          "Only DRAFT outgoing letters can be submitted");
    }
    CorrespondenceRegister register =
        registerService.requireValidForDirection(
            letter.getCompanyId(), letter.getRegisterId(), LetterDirection.OUTGOING);
    if (!workflow.hasConfiguredRoute(letter.getCompanyId(), TEMPLATE_OUTGOING_LETTER)) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_APPROVAL_ROUTE_NOT_CONFIGURED,
          "Approval route for OUTGOING_LETTER is not configured");
    }
    WorkflowFacade.SubmittedRequest submitted =
        workflow.submitSystemRequest(
            letter.getCompanyId(),
            letter.getAuthorAccountId(),
            TEMPLATE_OUTGOING_LETTER,
            Map.of(
                "register_name",
                register.getName(),
                "subject",
                letter.getSubject(),
                "recipient",
                letter.getRecipient()));
    if (submitted.approvedImmediately()) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_APPROVAL_ROUTE_NOT_CONFIGURED,
          "Approval route for OUTGOING_LETTER must have at least one active step");
    }
    letter.markSubmitted(submitted.requestId());
    CorrespondenceLetter saved = letters.saveAndFlush(letter);
    audit.letter(
        saved.getCompanyId(),
        caller,
        AuditAction.UPDATE,
        saved.getId(),
        "status",
        "workflowRequestId");
    return CorrespondenceMapper.toOutgoingDetail(saved, register.getName(), submitted.steps());
  }

  /** Withdraws a pending approval back to DRAFT, or cancels an editable DRAFT. */
  @Transactional
  public OutgoingLetterDetailResponse cancel(UUID id, OutgoingActionRequest request) {
    CorrespondenceLetter letter = lockOutgoing(id);
    final CallerAccess caller = guard.requireEditOutgoing(letter);
    if (request != null && request.version() != null) {
      StaleEdits.check(request.version(), letter.getVersion());
    }
    if (!CorrespondenceRules.canCancelOutgoing(letter.getStatus())) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_INVALID_STATE,
          "Only DRAFT or PENDING_APPROVAL outgoing letters can be cancelled");
    }
    if (letter.getStatus() == LetterStatus.PENDING_APPROVAL) {
      if (letter.getWorkflowRequestId() != null) {
        workflow.cancelSystemRequest(letter.getWorkflowRequestId(), letter.getAuthorAccountId());
      }
      letter.returnToDraft(null);
    } else {
      letter.markCancelled();
    }
    CorrespondenceLetter saved = letters.saveAndFlush(letter);
    audit.letter(saved.getCompanyId(), caller, AuditAction.UPDATE, saved.getId(), "status");
    return toDetail(saved);
  }

  /** Publishes a {@code NUMBERED} outgoing letter after attaching its signed scan (BR-35). */
  @Transactional
  public OutgoingLetterDetailResponse publish(UUID id, PublishOutgoingRequest request) {
    CorrespondenceLetter letter = lockOutgoing(id);
    final CallerAccess caller = guard.requireCompanyScope(letter.getCompanyId(), Action.UPDATE);
    if (request != null && request.version() != null) {
      StaleEdits.check(request.version(), letter.getVersion());
    }
    if (!CorrespondenceRules.canPublishOutgoing(letter.getStatus())) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_INVALID_STATE,
          "Only NUMBERED outgoing letters can be published");
    }
    if (request == null || request.scanAttachmentId() == null) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_SCAN_REQUIRED,
          "Signed scan attachment is required to publish");
    }
    AttachmentFacade.StoredAttachment scan =
        attachmentService.requireValid(
            letter.getCompanyId(), request.scanAttachmentId(), AttachmentKind.SCAN);
    letter.publish(
        scan.id(), scan.originalName(), caller.accountId(), actorName(caller), clock.instant());
    CorrespondenceLetter saved = letters.saveAndFlush(letter);
    audit.letter(
        saved.getCompanyId(),
        caller,
        AuditAction.UPDATE,
        saved.getId(),
        "scanAttachmentId",
        "status");
    return toDetail(saved);
  }

  /**
   * Synchronizes outgoing letter state on {@link RequestDecided}. Locks {@code cor_letter} first
   * and then {@code cor_register} ({@code SELECT ... FOR UPDATE}) to guarantee collision-free
   * numbering without deadlocks (AC4, AC5, AC6).
   */
  @Transactional
  public void handleWorkflowDecision(RequestDecided event) {
    letters
        .findForUpdateByWorkflowRequestId(event.requestId())
        .ifPresent(letter -> applyWorkflowDecision(letter, event));
  }

  private void applyWorkflowDecision(CorrespondenceLetter letter, RequestDecided event) {
    if (letter.getStatus() != LetterStatus.PENDING_APPROVAL) {
      return;
    }
    if (event.outcome() == RequestDecided.Outcome.APPROVED) {
      CorrespondenceRegister register = registerService.lockById(letter.getRegisterId());
      int nextNumber = register.nextNumber();
      registers.saveAndFlush(register);
      String formatted =
          CorrespondenceRules.formatNumber(nextNumber, register.getYear(), register.getCode());
      letter.assignNumber(nextNumber, formatted, clock.instant());
      letters.saveAndFlush(letter);
      audit.letterSystem(
          letter.getCompanyId(),
          AuditAction.UPDATE,
          letter.getId(),
          "number",
          "formattedNumber",
          "status");
      return;
    }
    if (event.outcome() == RequestDecided.Outcome.REJECTED) {
      String reason =
          workflow
              .requestInfo(event.requestId())
              .map(WorkflowFacade.SystemRequestInfo::rejectionReason)
              .orElse(null);
      letter.returnToDraft(reason);
      letters.saveAndFlush(letter);
      audit.letterSystem(
          letter.getCompanyId(),
          AuditAction.UPDATE,
          letter.getId(),
          "status",
          "lastRejectionReason");
      return;
    }
    if (event.outcome() == RequestDecided.Outcome.CANCELLED) {
      letter.returnToDraft(null);
      letters.saveAndFlush(letter);
    }
  }

  private OutgoingLetterDetailResponse toDetail(CorrespondenceLetter letter) {
    String regName =
        registers.findById(letter.getRegisterId()).map(CorrespondenceRegister::getName).orElse("");
    List<WorkflowFacade.StepInfo> steps =
        letter.getWorkflowRequestId() == null
            ? List.of()
            : workflow
                .requestInfo(letter.getWorkflowRequestId())
                .map(WorkflowFacade.SystemRequestInfo::steps)
                .orElse(List.of());
    return CorrespondenceMapper.toOutgoingDetail(letter, regName, steps);
  }

  private CorrespondenceLetter lockOutgoing(UUID id) {
    return letters
        .findForUpdateById(id)
        .filter(l -> l.getDirection() == LetterDirection.OUTGOING)
        .orElseThrow(() ->
            new BusinessException(
                CorrespondenceErrorCode.COR_LETTER_NOT_FOUND, "Letter not found"));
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
}
