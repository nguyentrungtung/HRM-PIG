package vn.hrmpig.advance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Per-company settlement deadline settings (BR-45, default 15 days). */
@Entity
@Table(name = "adv_settings")
public class AdvanceSettings extends CompanyScopedEntity {

  public static final int DEFAULT_SETTLEMENT_DAYS = 15;

  @Column(name = "settlement_days", nullable = false)
  private int settlementDays = DEFAULT_SETTLEMENT_DAYS;

  /** JPA constructor. */
  protected AdvanceSettings() {}

  /** Creates default settings for a company. */
  public AdvanceSettings(UUID groupId, UUID companyId, int settlementDays) {
    super(groupId, companyId);
    this.settlementDays = settlementDays;
  }

  public int getSettlementDays() {
    return settlementDays;
  }

  public void setSettlementDays(int settlementDays) {
    this.settlementDays = settlementDays;
  }
}
