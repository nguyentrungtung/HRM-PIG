package vn.hrmpig.payroll.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Configurable per-bank Excel column template for salary payout files (US-35, BR-29, Q1). */
@Entity
@Table(name = "pay_bank_export_template")
public class BankExportTemplate extends CompanyScopedEntity {

  /** Template attributes bundled for clean constructor/update signatures. */
  public record TemplateSpec(
      String name,
      String bankCode,
      boolean isDefault,
      String transferNotePattern,
      String columnsJson) {}

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  @Column(name = "bank_code", length = 40)
  private String bankCode;

  @Column(name = "is_default", nullable = false)
  private boolean isDefault;

  @Column(name = "transfer_note_pattern", nullable = false, length = 200)
  private String transferNotePattern;

  @ColumnTransformer(write = "?::jsonb")
  @Column(name = "columns", nullable = false, columnDefinition = "jsonb")
  private String columnsJson;

  /** Required by JPA. */
  protected BankExportTemplate() {}

  /** Creates a new bank export template for {@code companyId}. */
  public BankExportTemplate(UUID groupId, UUID companyId, TemplateSpec spec) {
    super(groupId, companyId);
    apply(spec);
  }

  /** Updates mutable template settings. */
  public void apply(TemplateSpec spec) {
    this.name = spec.name();
    this.bankCode = spec.bankCode();
    this.isDefault = spec.isDefault();
    this.transferNotePattern = spec.transferNotePattern();
    this.columnsJson = spec.columnsJson();
  }

  /** Clears the default flag when another template becomes default. */
  public void clearDefault() {
    this.isDefault = false;
  }

  public String getName() {
    return name;
  }

  public String getBankCode() {
    return bankCode;
  }

  public boolean isDefault() {
    return isDefault;
  }

  public String getTransferNotePattern() {
    return transferNotePattern;
  }

  public String getColumnsJson() {
    return columnsJson;
  }
}
