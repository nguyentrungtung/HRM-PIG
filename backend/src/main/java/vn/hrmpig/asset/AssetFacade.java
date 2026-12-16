package vn.hrmpig.asset;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** What other modules may ask about assets (ADR-0022). */
public interface AssetFacade {

  /**
   * Assets an employee holds now, for the resignation checklist (US-47).
   *
   * @param employeeId the employee
   * @return held assets sorted by code
   */
  List<HeldAsset> heldBy(UUID employeeId);

  /**
   * Creates an asset In stock from an external source such as an advance settlement line (US-55,
   * ADR-0022). Enforces {@code ASSETS:CREATE} in {@code companyId}.
   *
   * @param companyId target company
   * @param asset asset details with {@code sourceRef}
   * @return id and code of the new asset
   */
  CreatedAsset createFromSource(UUID companyId, NewAsset asset);

  /**
   * Returns an asset held by {@code command.employeeId()} from an offboarding checklist item
   * (US-47, BR-31). If the asset is currently {@code IN_USE} by that employee, releases it
   * according to {@code command.condition()} and appends a {@code RETURNED} history row; if it was
   * already returned or moved to another holder/location, does nothing and reports {@code released
   * = false}.
   *
   * @param command checklist return details
   * @return outcome with asset code and whether the asset was released
   */
  ReturnOutcome returnFromChecklist(ChecklistReturn command);

  /** Return condition when reclaiming an asset via an offboarding checklist (BR-31). */
  enum ReturnCondition {
    GOOD,
    BROKEN,
    LOST
  }

  /**
   * Input to return an employee's asset from an offboarding checklist item (TASK-072).
   *
   * @param companyId company id
   * @param employeeId expected current holder
   * @param assetId asset id
   * @param condition return condition
   * @param date return date
   * @param note optional note
   * @param actorAccountId acting user account id
   * @param actorEmail acting user email
   */
  record ChecklistReturn(
      UUID companyId,
      UUID employeeId,
      UUID assetId,
      ReturnCondition condition,
      LocalDate date,
      String note,
      UUID actorAccountId,
      String actorEmail) {}

  /**
   * Result of returning an asset from an offboarding checklist item (TASK-072).
   *
   * @param released {@code true} if the asset was held by the employee and released now
   * @param assetCode asset code
   */
  record ReturnOutcome(boolean released, String assetCode) {}

  /**
   * An asset an employee holds.
   *
   * @param id the asset
   * @param code its code
   * @param name its name
   * @param since date it was given
   */
  record HeldAsset(UUID id, String code, String name, LocalDate since) {}

  /**
   * Input to create an asset from an external module (TASK-061).
   *
   * @param typeId asset type id
   * @param code optional explicit code; blank generates one
   * @param name asset name
   * @param serial optional serial
   * @param value purchase value in VND
   * @param purchaseDate purchase date
   * @param supplier optional supplier
   * @param note optional note
   * @param sourceRef back-reference to the source record
   */
  record NewAsset(
      UUID typeId,
      String code,
      String name,
      String serial,
      Long value,
      LocalDate purchaseDate,
      String supplier,
      String note,
      String sourceRef) {}

  /**
   * Created asset reference.
   *
   * @param id asset id
   * @param code asset code
   */
  record CreatedAsset(UUID id, String code) {}
}
