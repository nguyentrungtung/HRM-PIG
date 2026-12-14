package vn.hrmpig.advance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

/** One purchased item line inside an advance settlement (US-55, BR-45). */
@Entity
@Table(name = "adv_settlement_line")
public class AdvanceSettlementLine {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "advance_id", nullable = false, updatable = false)
  private UUID advanceId;

  @Column(name = "position", nullable = false)
  private int position;

  @Column(name = "description", nullable = false, length = 300)
  private String description;

  @Column(name = "purchase_date", nullable = false)
  private LocalDate purchaseDate;

  @Column(name = "amount", nullable = false)
  private long amount;

  @Column(name = "receipt_attachment_id")
  private UUID receiptAttachmentId;

  @Column(name = "receipt_name", length = 255)
  private String receiptName;

  @Column(name = "no_receipt_reason", length = 500)
  private String noReceiptReason;

  @Column(name = "asset_id")
  private UUID assetId;

  @Column(name = "asset_code", length = 40)
  private String assetCode;

  /** JPA constructor. */
  protected AdvanceSettlementLine() {}

  /** Creates a settlement line. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public AdvanceSettlementLine(
      UUID id,
      UUID advanceId,
      int position,
      String description,
      LocalDate purchaseDate,
      long amount,
      UUID receiptAttachmentId,
      String receiptName,
      String noReceiptReason) {
    this.id = id;
    this.advanceId = advanceId;
    this.position = position;
    this.description = description;
    this.purchaseDate = purchaseDate;
    this.amount = amount;
    this.receiptAttachmentId = receiptAttachmentId;
    this.receiptName = receiptName;
    this.noReceiptReason = noReceiptReason;
  }

  /** Links the asset created from this line. */
  public void linkAsset(UUID assetId, String assetCode) {
    this.assetId = assetId;
    this.assetCode = assetCode;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAdvanceId() {
    return advanceId;
  }

  public int getPosition() {
    return position;
  }

  public String getDescription() {
    return description;
  }

  public LocalDate getPurchaseDate() {
    return purchaseDate;
  }

  public long getAmount() {
    return amount;
  }

  public UUID getReceiptAttachmentId() {
    return receiptAttachmentId;
  }

  public String getReceiptName() {
    return receiptName;
  }

  public String getNoReceiptReason() {
    return noReceiptReason;
  }

  public UUID getAssetId() {
    return assetId;
  }

  public String getAssetCode() {
    return assetCode;
  }
}
