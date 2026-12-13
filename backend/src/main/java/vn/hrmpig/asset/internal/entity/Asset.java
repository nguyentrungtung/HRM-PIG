package vn.hrmpig.asset.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** An asset of a company with its holder or location (TAI_SAN, BR-31). */
@Entity
@Table(name = "ast_asset")
public class Asset extends CompanyScopedEntity {

  @Column(name = "type_id", nullable = false)
  private UUID typeId;

  @Column(name = "code", nullable = false, length = 40)
  private String code;

  @Column(name = "name", nullable = false, length = 200)
  private String name;

  @Column(name = "serial", length = 100)
  private String serial;

  @Column(name = "value")
  private Long value;

  @Column(name = "purchase_date")
  private LocalDate purchaseDate;

  @Column(name = "supplier", length = 200)
  private String supplier;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 12)
  private AssetStatus status = AssetStatus.IN_STOCK;

  @Column(name = "holder_employee_id")
  private UUID holderEmployeeId;

  @Column(name = "location_unit_id")
  private UUID locationUnitId;

  @Column(name = "location_note", length = 200)
  private String locationNote;

  @Column(name = "since")
  private LocalDate since;

  @Column(name = "photo_attachment_id")
  private UUID photoAttachmentId;

  @Column(name = "note", length = 1000)
  private String note;

  @Column(name = "source_ref", length = 100, updatable = false)
  private String sourceRef;

  /** JPA constructor. */
  protected Asset() {}

  /** Creates an asset In stock. */
  public Asset(UUID groupId, UUID companyId, UUID typeId, String code, String sourceRef) {
    super(groupId, companyId);
    this.typeId = typeId;
    this.code = code;
    this.sourceRef = sourceRef;
  }

  /** Sets the details HR may edit. */
  public void describe(
      UUID typeId,
      String code,
      String name,
      String serial,
      Long value,
      LocalDate purchaseDate,
      String supplier,
      String note) {
    this.typeId = typeId;
    this.code = code;
    this.name = name;
    this.serial = serial;
    this.value = value;
    this.purchaseDate = purchaseDate;
    this.supplier = supplier;
    this.note = note;
  }

  /** Gives the asset to an employee or places it at a unit; status becomes {@code next}. */
  public void place(
      AssetStatus next, UUID employeeId, UUID unitId, String locationNote, LocalDate since) {
    this.status = next;
    this.holderEmployeeId = employeeId;
    this.locationUnitId = unitId;
    this.locationNote = unitId == null ? null : locationNote;
    this.since = since;
  }

  /** Clears holder and location; status becomes {@code next}. */
  public void release(AssetStatus next) {
    this.status = next;
    this.holderEmployeeId = null;
    this.locationUnitId = null;
    this.locationNote = null;
    this.since = null;
  }

  /** Sets the status without touching holder or location. */
  public void setStatus(AssetStatus status) {
    this.status = status;
  }

  public void setPhotoAttachmentId(UUID photoAttachmentId) {
    this.photoAttachmentId = photoAttachmentId;
  }

  /** Whether someone holds the asset or it sits at a location. */
  public boolean isPlaced() {
    return holderEmployeeId != null || locationUnitId != null;
  }

  public UUID getTypeId() {
    return typeId;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }

  public String getSerial() {
    return serial;
  }

  public Long getValue() {
    return value;
  }

  public LocalDate getPurchaseDate() {
    return purchaseDate;
  }

  public String getSupplier() {
    return supplier;
  }

  public AssetStatus getStatus() {
    return status;
  }

  public UUID getHolderEmployeeId() {
    return holderEmployeeId;
  }

  public UUID getLocationUnitId() {
    return locationUnitId;
  }

  public String getLocationNote() {
    return locationNote;
  }

  public LocalDate getSince() {
    return since;
  }

  public UUID getPhotoAttachmentId() {
    return photoAttachmentId;
  }

  public String getNote() {
    return note;
  }

  public String getSourceRef() {
    return sourceRef;
  }
}
