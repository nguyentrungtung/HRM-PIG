package vn.hrmpig.advance;

import java.util.UUID;

/** Public queries of the advance module for other modules. */
public interface AdvanceFacade {

  /**
   * Count and total disbursed amount of unsettled advances ({@code DISBURSED} or {@code
   * PENDING_CONFIRMATION}) of {@code employeeId} in {@code companyId}.
   */
  UnsettledSummary unsettledBy(UUID companyId, UUID employeeId);

  /** Unsettled advances summary. */
  record UnsettledSummary(int count, long totalDisbursed) {}
}
