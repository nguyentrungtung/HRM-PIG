package vn.hrmpig.employee.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Per-company pseudonymization retention setting (US-52, BR-43, ADR-0015; default 10 years). */
@Entity
@Table(name = "emp_privacy_settings")
public class PrivacySettings extends CompanyScopedEntity {

  /** Default retention years before pseudonymization (ADR-0015). */
  public static final int DEFAULT_YEARS = 10;

  @Column(name = "pseudonymize_after_years", nullable = false)
  private int pseudonymizeAfterYears = DEFAULT_YEARS;

  /** JPA constructor. */
  protected PrivacySettings() {}

  /** Creates company privacy settings. */
  public PrivacySettings(UUID groupId, UUID companyId, int pseudonymizeAfterYears) {
    super(groupId, companyId);
    this.pseudonymizeAfterYears = pseudonymizeAfterYears;
  }

  public int getPseudonymizeAfterYears() {
    return pseudonymizeAfterYears;
  }

  public void setPseudonymizeAfterYears(int pseudonymizeAfterYears) {
    this.pseudonymizeAfterYears = pseudonymizeAfterYears;
  }
}
