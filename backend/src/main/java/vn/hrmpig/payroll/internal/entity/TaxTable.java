package vn.hrmpig.payroll.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;
import vn.hrmpig.payroll.internal.dto.TaxTableType;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Effective-dated insurance, PIT bracket, or family deduction configuration (BR-28, US-32). */
@Entity
@Table(name = "pay_tax_table")
public class TaxTable extends CompanyScopedEntity {

  @Enumerated(EnumType.STRING)
  @Column(name = "table_type", nullable = false, updatable = false, length = 30)
  private TaxTableType tableType;

  @Column(name = "effective_from", nullable = false)
  private LocalDate effectiveFrom;

  @Column(name = "note", length = 500)
  private String note;

  @ColumnTransformer(write = "?::jsonb")
  @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
  private String payloadJson;

  /** Required by JPA. */
  protected TaxTable() {}

  /** Creates an effective-dated tax/insurance configuration row. */
  public TaxTable(
      UUID groupId,
      UUID companyId,
      TaxTableType tableType,
      LocalDate effectiveFrom,
      String note,
      String payloadJson) {
    super(groupId, companyId);
    this.tableType = tableType;
    this.effectiveFrom = effectiveFrom;
    this.note = note;
    this.payloadJson = payloadJson;
  }

  /** Replaces effective date, note, and validated JSON payload. */
  public void update(LocalDate effectiveFrom, String note, String payloadJson) {
    this.effectiveFrom = effectiveFrom;
    this.note = note;
    this.payloadJson = payloadJson;
  }

  public TaxTableType getTableType() {
    return tableType;
  }

  public LocalDate getEffectiveFrom() {
    return effectiveFrom;
  }

  public String getNote() {
    return note;
  }

  public String getPayloadJson() {
    return payloadJson;
  }
}
