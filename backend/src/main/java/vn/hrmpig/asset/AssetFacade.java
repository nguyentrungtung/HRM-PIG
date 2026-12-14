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
   * An asset an employee holds.
   *
   * @param id the asset
   * @param code its code
   * @param name its name
   * @param since date it was given
   */
  record HeldAsset(UUID id, String code, String name, LocalDate since) {}
}
