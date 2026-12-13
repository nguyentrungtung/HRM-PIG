package vn.hrmpig.employee.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import vn.hrmpig.employee.ContractType;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** A labour contract of an employee (US-07, BR-06). */
@Entity
@Table(name = "emp_contract")
public class EmploymentContract extends CompanyScopedEntity {

  /** Fields named in the audit log (BR-20). */
  public enum Field {
    /** Contract number. */
    NUMBER,
    /** Contract kind. */
    TYPE,
    /** First day. */
    START_DATE,
    /** Last day. */
    END_DATE,
    /** Attached scan. */
    SCAN_DOCUMENT,
    /** Free note. */
    NOTE,
    /** Early end. */
    TERMINATION
  }

  @Column(name = "employee_id", nullable = false, updatable = false)
  private UUID employeeId;

  @Column(name = "number", nullable = false)
  private String number;

  @Enumerated(EnumType.STRING)
  @Column(name = "type", nullable = false)
  private ContractType type;

  @Column(name = "start_date", nullable = false)
  private LocalDate startDate;

  @Column(name = "end_date")
  private LocalDate endDate;

  @Column(name = "scan_document_id")
  private UUID scanDocumentId;

  @Column(name = "note")
  private String note;

  @Column(name = "terminated_on")
  private LocalDate terminatedOn;

  @Column(name = "termination_reason")
  private String terminationReason;

  @Column(name = "expiry_notified_at")
  private Instant expiryNotifiedAt;

  /** For JPA only. */
  protected EmploymentContract() {}

  /** A new contract of {@code employeeId}. */
  public EmploymentContract(UUID groupId, UUID companyId, UUID employeeId) {
    super(groupId, companyId);
    this.employeeId = employeeId;
  }

  /**
   * Sets the terms; a changed end date opens a new reminder.
   *
   * @return names of the changed fields
   */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public Set<Field> apply(
      String number,
      ContractType type,
      LocalDate startDate,
      LocalDate endDate,
      UUID scanDocumentId,
      String note) {
    Set<Field> changed = EnumSet.noneOf(Field.class);
    final String cleanNote = note == null || note.isBlank() ? null : note.strip();
    mark(changed, Field.NUMBER, this.number, number.strip());
    mark(changed, Field.TYPE, this.type, type);
    mark(changed, Field.START_DATE, this.startDate, startDate);
    mark(changed, Field.END_DATE, this.endDate, endDate);
    mark(changed, Field.SCAN_DOCUMENT, this.scanDocumentId, scanDocumentId);
    mark(changed, Field.NOTE, this.note, cleanNote);
    this.number = number.strip();
    this.type = type;
    this.startDate = startDate;
    if (!Objects.equals(this.endDate, endDate)) {
      this.expiryNotifiedAt = null;
    }
    this.endDate = endDate;
    this.scanDocumentId = scanDocumentId;
    this.note = cleanNote;
    return changed;
  }

  /** Ends the contract early on {@code day}. */
  public void terminate(LocalDate day, String reason) {
    this.terminatedOn = day;
    this.terminationReason = reason.strip();
  }

  /** Remembers that HR was reminded of the coming end. */
  public void markExpiryNotified(Instant at) {
    this.expiryNotifiedAt = at;
  }

  private static void mark(Set<Field> changed, Field field, Object before, Object after) {
    if (!Objects.equals(before, after)) {
      changed.add(field);
    }
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public String getNumber() {
    return number;
  }

  public ContractType getType() {
    return type;
  }

  public LocalDate getStartDate() {
    return startDate;
  }

  public LocalDate getEndDate() {
    return endDate;
  }

  public UUID getScanDocumentId() {
    return scanDocumentId;
  }

  public String getNote() {
    return note;
  }

  public LocalDate getTerminatedOn() {
    return terminatedOn;
  }

  public String getTerminationReason() {
    return terminationReason;
  }

  public Instant getExpiryNotifiedAt() {
    return expiryNotifiedAt;
  }
}
