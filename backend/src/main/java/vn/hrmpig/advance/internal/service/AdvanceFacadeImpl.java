package vn.hrmpig.advance.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.advance.AdvanceFacade;
import vn.hrmpig.advance.internal.dto.UnsettledSummaryResponse;

/** Delegates {@link AdvanceFacade} to {@link AdvanceService}. */
@Service
class AdvanceFacadeImpl implements AdvanceFacade {

  private final AdvanceService advanceService;

  AdvanceFacadeImpl(AdvanceService advanceService) {
    this.advanceService = advanceService;
  }

  @Override
  @Transactional(readOnly = true)
  public UnsettledSummary unsettledBy(UUID companyId, UUID employeeId) {
    UnsettledSummaryResponse summary = advanceService.summarize(companyId, employeeId);
    return new UnsettledSummary(summary.count(), summary.totalDisbursed());
  }
}
