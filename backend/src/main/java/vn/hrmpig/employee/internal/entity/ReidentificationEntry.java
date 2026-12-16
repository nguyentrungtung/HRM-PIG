package vn.hrmpig.employee.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * Encrypted original identity payload of a pseudonymized employee (ADR-0015, SEC-18). Encrypted
 * with independent {@code APP_REID_KEY} via {@code ReidCipher}.
 */
@Entity
@Table(name = "emp_reidentification")
public class ReidentificationEntry extends CompanyScopedEntity {

  @Column(name = "pseudonym", nullable = false, updatable = false, length = 40)
  private String pseudonym;

  @Column(name = "employee_id", nullable = false, updatable = false)
  private UUID employeeId;

  @Column(name = "payload_enc", nullable = false, updatable = false)
  private byte[] payloadEnc;

  @Column(name = "key_version", nullable = false, updatable = false)
  private int keyVersion;

  /** JPA constructor. */
  protected ReidentificationEntry() {}

  /** Creates an immutable re-identification entry. */
  public ReidentificationEntry(
      UUID groupId,
      UUID companyId,
      String pseudonym,
      UUID employeeId,
      byte[] payloadEnc,
      int keyVersion) {
    super(groupId, companyId);
    this.pseudonym = pseudonym;
    this.employeeId = employeeId;
    this.payloadEnc = payloadEnc.clone();
    this.keyVersion = keyVersion;
  }

  public String getPseudonym() {
    return pseudonym;
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public byte[] getPayloadEnc() {
    return payloadEnc.clone();
  }

  public int getKeyVersion() {
    return keyVersion;
  }
}
