package vn.hrmpig.correspondence.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.correspondence.LetterDirection;
import vn.hrmpig.correspondence.LetterStatus;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Incoming or outgoing correspondence record (US-42, US-43, BR-34, BR-35). */
@Entity
@Table(name = "cor_letter")
public class CorrespondenceLetter extends CompanyScopedEntity {

  @Column(name = "register_id", nullable = false, updatable = false)
  private UUID registerId;

  @Enumerated(EnumType.STRING)
  @Column(name = "direction", nullable = false, updatable = false, length = 10)
  private LetterDirection direction;

  @Column(name = "year", nullable = false, updatable = false)
  private int year;

  @Column(name = "number")
  private Integer number;

  @Column(name = "formatted_number", length = 50)
  private String formattedNumber;

  @Column(name = "subject", nullable = false, length = 500)
  private String subject;

  @Column(name = "content")
  private String content;

  @Column(name = "original_number", length = 100)
  private String originalNumber;

  @Column(name = "document_date")
  private LocalDate documentDate;

  @Column(name = "received_date")
  private LocalDate receivedDate;

  @Column(name = "sender", length = 255)
  private String sender;

  @Column(name = "recipient", length = 255)
  private String recipient;

  @Column(name = "author_employee_id")
  private UUID authorEmployeeId;

  @Column(name = "author_account_id")
  private UUID authorAccountId;

  @Column(name = "author_unit_id")
  private UUID authorUnitId;

  @Column(name = "author_name", length = 200)
  private String authorName;

  @Column(name = "workflow_request_id")
  private UUID workflowRequestId;

  @Column(name = "last_rejection_reason", length = 500)
  private String lastRejectionReason;

  @Column(name = "numbered_at")
  private Instant numberedAt;

  @Column(name = "published_at")
  private Instant publishedAt;

  @Column(name = "published_by_account_id")
  private UUID publishedByAccountId;

  @Column(name = "published_by_name", length = 200)
  private String publishedByName;

  @Column(name = "draft_attachment_id")
  private UUID draftAttachmentId;

  @Column(name = "draft_attachment_name", length = 255)
  private String draftAttachmentName;

  @Column(name = "scan_attachment_id")
  private UUID scanAttachmentId;

  @Column(name = "scan_attachment_name", length = 255)
  private String scanAttachmentName;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private LetterStatus status;

  /** For JPA only. */
  protected CorrespondenceLetter() {}

  private CorrespondenceLetter(UUID groupId, UUID companyId, UUID registerId, LetterDirection dir) {
    super(groupId, companyId);
    this.registerId = registerId;
    this.direction = dir;
  }

  /** Creates a newly registered incoming letter with its sequential number already assigned. */
  public static CorrespondenceLetter incoming(
      UUID groupId, UUID companyId, UUID registerId, IncomingSpec spec, NumberInfo numberInfo) {
    CorrespondenceLetter letter =
        new CorrespondenceLetter(groupId, companyId, registerId, LetterDirection.INCOMING);
    letter.year = numberInfo.year();
    letter.number = numberInfo.number();
    letter.formattedNumber = numberInfo.formattedNumber();
    letter.subject = spec.subject();
    letter.content = spec.content();
    letter.originalNumber = spec.originalNumber();
    letter.documentDate = spec.documentDate();
    letter.receivedDate = spec.receivedDate();
    letter.sender = spec.sender();
    letter.scanAttachmentId = spec.scanAttachmentId();
    letter.scanAttachmentName = spec.scanAttachmentName();
    letter.status = LetterStatus.NEW;
    return letter;
  }

  /** Creates an outgoing letter draft without a number yet (BR-35). */
  public static CorrespondenceLetter outgoingDraft(
      UUID groupId,
      UUID companyId,
      UUID registerId,
      int year,
      OutgoingDraftSpec spec,
      AuthorInfo author) {
    CorrespondenceLetter letter =
        new CorrespondenceLetter(groupId, companyId, registerId, LetterDirection.OUTGOING);
    letter.year = year;
    letter.subject = spec.subject();
    letter.content = spec.content();
    letter.recipient = spec.recipient();
    letter.draftAttachmentId = spec.draftAttachmentId();
    letter.draftAttachmentName = spec.draftAttachmentName();
    letter.authorEmployeeId = author.employeeId();
    letter.authorAccountId = author.accountId();
    letter.authorUnitId = author.unitId();
    letter.authorName = author.fullName();
    letter.status = LetterStatus.DRAFT;
    return letter;
  }

  /**
   * Updates incoming letter metadata and optional scan while preserving immutable number fields.
   */
  public void updateIncomingMetadata(IncomingSpec spec) {
    this.originalNumber = spec.originalNumber();
    this.documentDate = spec.documentDate();
    this.receivedDate = spec.receivedDate();
    this.sender = spec.sender();
    this.subject = spec.subject();
    this.content = spec.content();
    this.scanAttachmentId = spec.scanAttachmentId();
    this.scanAttachmentName = spec.scanAttachmentName();
  }

  /** Moves an incoming letter to {@code IN_PROGRESS} on assignment. */
  public void markInProgress() {
    this.status = LetterStatus.IN_PROGRESS;
  }

  /** Marks an incoming letter as {@code COMPLETED} when all assignments finish. */
  public void markCompleted() {
    this.status = LetterStatus.COMPLETED;
  }

  /** Updates an outgoing draft before approval submission. */
  public void updateOutgoingDraft(OutgoingDraftSpec spec) {
    this.subject = spec.subject();
    this.content = spec.content();
    this.recipient = spec.recipient();
    this.draftAttachmentId = spec.draftAttachmentId();
    this.draftAttachmentName = spec.draftAttachmentName();
  }

  /** Links the workflow request and moves an outgoing draft to {@code PENDING_APPROVAL}. */
  public void markSubmitted(UUID requestId) {
    this.workflowRequestId = requestId;
    this.status = LetterStatus.PENDING_APPROVAL;
  }

  /**
   * Returns a rejected or withdrawn outgoing letter to {@code DRAFT} without assigning a number.
   */
  public void returnToDraft(String rejectionReason) {
    this.status = LetterStatus.DRAFT;
    if (rejectionReason != null) {
      this.lastRejectionReason = rejectionReason;
    }
  }

  /** Cancels an editable outgoing draft. */
  public void markCancelled() {
    this.status = LetterStatus.CANCELLED;
  }

  /** Assigns sequential number on final workflow approval (AC4, AC5). */
  public void assignNumber(int number, String formattedNumber, Instant at) {
    this.number = number;
    this.formattedNumber = formattedNumber;
    this.numberedAt = at;
    this.status = LetterStatus.NUMBERED;
  }

  /** Attaches the signed scan and locks the outgoing letter as {@code PUBLISHED}. */
  public void publish(
      UUID scanId, String scanName, UUID actorAccountId, String actorName, Instant at) {
    this.scanAttachmentId = scanId;
    this.scanAttachmentName = scanName;
    this.publishedByAccountId = actorAccountId;
    this.publishedByName = actorName;
    this.publishedAt = at;
    this.status = LetterStatus.PUBLISHED;
  }

  public UUID getRegisterId() {
    return registerId;
  }

  public LetterDirection getDirection() {
    return direction;
  }

  public int getYear() {
    return year;
  }

  public Integer getNumber() {
    return number;
  }

  public String getFormattedNumber() {
    return formattedNumber;
  }

  public String getSubject() {
    return subject;
  }

  public String getContent() {
    return content;
  }

  public String getOriginalNumber() {
    return originalNumber;
  }

  public LocalDate getDocumentDate() {
    return documentDate;
  }

  public LocalDate getReceivedDate() {
    return receivedDate;
  }

  public String getSender() {
    return sender;
  }

  public String getRecipient() {
    return recipient;
  }

  public UUID getAuthorEmployeeId() {
    return authorEmployeeId;
  }

  public UUID getAuthorAccountId() {
    return authorAccountId;
  }

  public UUID getAuthorUnitId() {
    return authorUnitId;
  }

  public String getAuthorName() {
    return authorName;
  }

  public UUID getWorkflowRequestId() {
    return workflowRequestId;
  }

  public String getLastRejectionReason() {
    return lastRejectionReason;
  }

  public Instant getNumberedAt() {
    return numberedAt;
  }

  public Instant getPublishedAt() {
    return publishedAt;
  }

  public UUID getPublishedByAccountId() {
    return publishedByAccountId;
  }

  public String getPublishedByName() {
    return publishedByName;
  }

  public UUID getDraftAttachmentId() {
    return draftAttachmentId;
  }

  public String getDraftAttachmentName() {
    return draftAttachmentName;
  }

  public UUID getScanAttachmentId() {
    return scanAttachmentId;
  }

  public String getScanAttachmentName() {
    return scanAttachmentName;
  }

  public LetterStatus getStatus() {
    return status;
  }

  /** Incoming letter metadata payload. */
  public record IncomingSpec(
      String originalNumber,
      LocalDate documentDate,
      LocalDate receivedDate,
      String sender,
      String subject,
      String content,
      UUID scanAttachmentId,
      String scanAttachmentName) {}

  /** Assigned register number and formatted representation. */
  public record NumberInfo(int year, int number, String formattedNumber) {}

  /** Outgoing draft metadata payload. */
  public record OutgoingDraftSpec(
      String subject,
      String content,
      String recipient,
      UUID draftAttachmentId,
      String draftAttachmentName) {}

  /** Author identity snapshot at draft creation. */
  public record AuthorInfo(UUID employeeId, UUID accountId, UUID unitId, String fullName) {}
}
