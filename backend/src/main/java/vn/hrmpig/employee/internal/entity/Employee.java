package vn.hrmpig.employee.internal.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.Gender;
import vn.hrmpig.employee.internal.dto.EmployeeRequest;
import vn.hrmpig.shared.crypto.EncryptedStringConverter;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * An employee record (US-02). National id, tax codes, social insurance number and bank account are
 * stored encrypted (BR-03, ADR-0013); the national id also as an HMAC blind index for BR-04.
 */
@Entity
@Table(name = "emp_employee")
public class Employee extends CompanyScopedEntity {

  @Column(name = "code", nullable = false, updatable = false)
  private String code;

  @Column(name = "unit_id", nullable = false)
  private UUID unitId;

  @Column(name = "manager_id")
  private UUID managerId;

  @Column(name = "full_name", nullable = false)
  private String fullName;

  @Column(name = "date_of_birth")
  private LocalDate dateOfBirth;

  @Enumerated(EnumType.STRING)
  @Column(name = "gender", nullable = false)
  private Gender gender;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "national_id", nullable = false)
  private String nationalId;

  @Column(name = "national_id_hash", nullable = false)
  private String nationalIdHash;

  @Column(name = "phone", nullable = false)
  private String phone;

  @Column(name = "email", nullable = false)
  private String email;

  @Column(name = "hire_date", nullable = false)
  private LocalDate hireDate;

  @Column(name = "job_title", nullable = false)
  private String jobTitle;

  @Column(name = "attendance_code")
  private String attendanceCode;

  @Column(name = "address")
  private String address;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "tax_code")
  private String taxCode;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "social_insurance_no")
  private String socialInsuranceNo;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "bank_account")
  private String bankAccount;

  @Column(name = "bank_name")
  private String bankName;

  @Embedded private EmergencyContact emergencyContact;

  @ElementCollection
  @CollectionTable(name = "emp_dependent", joinColumns = @JoinColumn(name = "employee_id"))
  @OrderColumn(name = "position")
  private List<Dependent> dependents = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "emp_education", joinColumns = @JoinColumn(name = "employee_id"))
  @OrderColumn(name = "position")
  private List<Education> education = new ArrayList<>();

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false)
  private EmployeeStatus status;

  @Column(name = "account_id")
  private UUID accountId;

  /** Last working day once leaving is recorded (BR-41, TASK-023); null otherwise. */
  @Column(name = "leaving_on")
  private LocalDate leavingOn;

  @Column(name = "leaving_reason", length = 500)
  private String leavingReason;

  @Column(name = "pseudonym", length = 40)
  private String pseudonym;

  @Column(name = "pseudonymized_at")
  private Instant pseudonymizedAt;

  /** Values of the company's custom fields by field id (US-03); hidden fields keep theirs. */
  @Convert(converter = JsonText.StringMap.class)
  @Column(name = "custom_values", nullable = false)
  private Map<String, String> customValues = new LinkedHashMap<>();

  /** For JPA only. */
  protected Employee() {}

  /**
   * A new working record; fill it with {@link #apply}.
   *
   * @param groupId group
   * @param companyId company
   * @param code employee code (BR-04), never changed
   */
  public Employee(UUID groupId, UUID companyId, String code) {
    super(groupId, companyId);
    this.code = code;
    this.status = EmployeeStatus.ACTIVE;
  }

  /**
   * Copies the editable fields of {@code request}.
   *
   * @param request validated body
   * @param nationalIdIndex blind index of the national id
   * @return names of the fields whose value changed
   */
  public Set<EmployeeField> apply(EmployeeRequest request, String nationalIdIndex) {
    Changes changes = new Changes();
    unitId = changes.set(EmployeeField.UNIT, unitId, request.unitId());
    managerId = changes.set(EmployeeField.MANAGER, managerId, request.managerId());
    fullName = changes.set(EmployeeField.FULL_NAME, fullName, request.fullName().strip());
    dateOfBirth = changes.set(EmployeeField.DATE_OF_BIRTH, dateOfBirth, request.dateOfBirth());
    gender = changes.set(EmployeeField.GENDER, gender, request.gender());
    nationalId = changes.set(EmployeeField.NATIONAL_ID, nationalId, request.nationalId());
    nationalIdHash = nationalIdIndex;
    phone = changes.set(EmployeeField.PHONE, phone, request.phone());
    email = changes.set(EmployeeField.EMAIL, email, request.email().strip());
    hireDate = changes.set(EmployeeField.HIRE_DATE, hireDate, request.hireDate());
    jobTitle = changes.set(EmployeeField.JOB_TITLE, jobTitle, request.jobTitle().strip());
    attendanceCode =
        changes.set(EmployeeField.ATTENDANCE_CODE, attendanceCode, text(request.attendanceCode()));
    address = changes.set(EmployeeField.ADDRESS, address, text(request.address()));
    taxCode = changes.set(EmployeeField.TAX_CODE, taxCode, text(request.taxCode()));
    socialInsuranceNo =
        changes.set(
            EmployeeField.SOCIAL_INSURANCE_NO,
            socialInsuranceNo,
            text(request.socialInsuranceNo()));
    bankAccount = changes.set(EmployeeField.BANK_ACCOUNT, bankAccount, text(request.bankAccount()));
    bankName = changes.set(EmployeeField.BANK_NAME, bankName, text(request.bankName()));
    EmergencyContact contact = contact(request);
    changes.mark(EmployeeField.EMERGENCY_CONTACT, !Objects.equals(emergencyContact, contact));
    emergencyContact = contact;
    replaceDependents(request, changes);
    List<Education> courses = courses(request);
    changes.mark(EmployeeField.EDUCATION, !education.equals(courses));
    education.clear();
    education.addAll(courses);
    return changes.fields();
  }

  /**
   * Takes the post of a work-history row that has started (TASK-018 transfer).
   *
   * @param post unit, title and direct manager
   * @return names of the fields whose value changed
   */
  public Set<EmployeeField> moveTo(Assignment.Post post) {
    Changes changes = new Changes();
    unitId = changes.set(EmployeeField.UNIT, unitId, post.unitId());
    managerId = changes.set(EmployeeField.MANAGER, managerId, post.managerId());
    jobTitle = changes.set(EmployeeField.JOB_TITLE, jobTitle, post.jobTitle());
    return changes.fields();
  }

  /** The current post: unit, title and direct manager. */
  public Assignment.Post post() {
    return new Assignment.Post(unitId, jobTitle, managerId);
  }

  /**
   * Replaces the custom field values (already checked by the caller).
   *
   * @return whether any value changed
   */
  public boolean replaceCustomValues(Map<String, String> values) {
    if (customValues.equals(values)) {
      return false;
    }
    customValues = new LinkedHashMap<>(values);
    return true;
  }

  /** Custom field values by field id; read-only view. */
  public Map<String, String> getCustomValues() {
    return Map.copyOf(customValues);
  }

  /** Links the record to the login account with the same e-mail (or unlinks with null). */
  public void linkAccount(UUID account) {
    this.accountId = account;
  }

  private void replaceDependents(EmployeeRequest request, Changes changes) {
    List<Dependent> next =
        request.dependents().stream()
            .map(d ->
                new Dependent(
                    d.fullName().strip(), d.relation().strip(), d.dateOfBirth(), text(d.taxCode())))
            .toList();
    boolean samePeople =
        dependents.size() == next.size()
            && IntStream.range(0, next.size())
                .allMatch(i -> dependents.get(i).samePerson(next.get(i)));
    List<String> oldCodes = dependents.stream().map(Dependent::getTaxCode).toList();
    List<String> newCodes = next.stream().map(Dependent::getTaxCode).toList();
    boolean anyCode =
        oldCodes.stream().anyMatch(Objects::nonNull)
            || newCodes.stream().anyMatch(Objects::nonNull);
    changes.mark(EmployeeField.DEPENDENTS, !samePeople);
    changes.mark(EmployeeField.DEPENDENT_TAX_CODE, anyCode && !oldCodes.equals(newCodes));
    dependents.clear();
    dependents.addAll(next);
  }

  private static List<Education> courses(EmployeeRequest request) {
    return request.education().stream()
        .map(e ->
            new Education(
                e.level().strip(), e.school().strip(), text(e.major()), e.graduationYear()))
        .toList();
  }

  private static EmergencyContact contact(EmployeeRequest request) {
    if (request.emergencyContact() == null) {
      return null;
    }
    EmergencyContact contact =
        new EmergencyContact(
            text(request.emergencyContact().name()),
            text(request.emergencyContact().relation()),
            text(request.emergencyContact().phone()));
    return contact.isEmpty() ? null : contact;
  }

  private static String text(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  public String getCode() {
    return code;
  }

  public UUID getUnitId() {
    return unitId;
  }

  public UUID getManagerId() {
    return managerId;
  }

  public String getFullName() {
    return fullName;
  }

  public LocalDate getDateOfBirth() {
    return dateOfBirth;
  }

  public Gender getGender() {
    return gender;
  }

  public String getNationalId() {
    return nationalId;
  }

  public String getPhone() {
    return phone;
  }

  public String getEmail() {
    return email;
  }

  public LocalDate getHireDate() {
    return hireDate;
  }

  public String getJobTitle() {
    return jobTitle;
  }

  public String getAttendanceCode() {
    return attendanceCode;
  }

  /** Sets the timekeeper code found in an attendance import (TASK-036 AC28). */
  public void assignAttendanceCode(String code) {
    this.attendanceCode = code;
  }

  public String getAddress() {
    return address;
  }

  public String getTaxCode() {
    return taxCode;
  }

  public String getSocialInsuranceNo() {
    return socialInsuranceNo;
  }

  public String getBankAccount() {
    return bankAccount;
  }

  public String getBankName() {
    return bankName;
  }

  public EmergencyContact getEmergencyContact() {
    return emergencyContact;
  }

  public List<Dependent> getDependents() {
    return List.copyOf(dependents);
  }

  public List<Education> getEducation() {
    return List.copyOf(education);
  }

  public EmployeeStatus getStatus() {
    return status;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public LocalDate getLeavingOn() {
    return leavingOn;
  }

  public String getLeavingReason() {
    return leavingReason;
  }

  /** Records (or moves) the last working day; the record stays working until that day ends. */
  public void recordLeaving(LocalDate lastDay, String reason) {
    this.leavingOn = lastDay;
    this.leavingReason = reason;
  }

  /** Withdraws a recorded leaving before it takes effect. */
  public void cancelLeaving() {
    this.leavingOn = null;
    this.leavingReason = null;
  }

  /** The last working day has passed: the employee has left (BR-41). */
  public void leave() {
    this.status = EmployeeStatus.TERMINATED;
  }

  public String getPseudonym() {
    return pseudonym;
  }

  public Instant getPseudonymizedAt() {
    return pseudonymizedAt;
  }

  public boolean isPseudonymized() {
    return pseudonymizedAt != null;
  }

  /**
   * Replaces personally identifying fields with {@code psn} while preserving employment,
   * work-history, contract, and attendance facts (US-52, ADR-0015).
   */
  public void pseudonymize(String psn, Instant at) {
    this.pseudonym = psn;
    this.pseudonymizedAt = at;
    this.fullName = psn;
    this.dateOfBirth = null;
    this.nationalId = psn;
    this.nationalIdHash = psn;
    this.phone = psn;
    this.email = psn.toLowerCase(Locale.ROOT) + "@pseudonym.local";
    this.address = psn;
    this.taxCode = psn;
    this.socialInsuranceNo = psn;
    this.bankAccount = psn;
    this.bankName = null;
    this.emergencyContact = null;
    this.accountId = null;
    this.dependents.clear();
  }
}
