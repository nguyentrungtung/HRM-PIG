package vn.hrmpig.asset.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.UuidGenerator;

/**
 * One row of an asset's history (LICH_SU_TAI_SAN, BR-31). Append-only: the entity is immutable and
 * a database trigger rejects UPDATE and DELETE.
 */
@Entity
@Immutable
@Table(name = "ast_asset_event")
public class AssetEvent {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @Column(name = "group_id", nullable = false)
  private UUID groupId;

  @Column(name = "company_id", nullable = false)
  private UUID companyId;

  @Column(name = "asset_id", nullable = false)
  private UUID assetId;

  @Enumerated(EnumType.STRING)
  @Column(name = "action", nullable = false, length = 16)
  private AssetEventAction action;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 12)
  private AssetStatus status;

  @Column(name = "holder_employee_id")
  private UUID holderEmployeeId;

  @Column(name = "location_unit_id")
  private UUID locationUnitId;

  @Column(name = "location_note", length = 200)
  private String locationNote;

  @Enumerated(EnumType.STRING)
  @Column(name = "condition", length = 8)
  private AssetCondition condition;

  @Column(name = "event_date", nullable = false)
  private LocalDate eventDate;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "actor_email", nullable = false, length = 255)
  private String actorEmail;

  @Column(name = "note", length = 500)
  private String note;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  /** JPA constructor. */
  protected AssetEvent() {}

  /** Records what just happened to {@code asset}, with its state after the change. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public AssetEvent(
      Asset asset,
      AssetEventAction action,
      AssetCondition condition,
      LocalDate eventDate,
      UUID actorAccountId,
      String actorEmail,
      String note,
      Instant createdAt) {
    this.groupId = asset.getGroupId();
    this.companyId = asset.getCompanyId();
    this.assetId = asset.getId();
    this.action = action;
    this.status = asset.getStatus();
    this.holderEmployeeId = asset.getHolderEmployeeId();
    this.locationUnitId = asset.getLocationUnitId();
    this.locationNote = asset.getLocationNote();
    this.condition = condition;
    this.eventDate = eventDate;
    this.actorAccountId = actorAccountId;
    this.actorEmail = actorEmail;
    this.note = note;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAssetId() {
    return assetId;
  }

  public AssetEventAction getAction() {
    return action;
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

  public AssetCondition getCondition() {
    return condition;
  }

  public LocalDate getEventDate() {
    return eventDate;
  }

  public String getActorEmail() {
    return actorEmail;
  }

  public String getNote() {
    return note;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
