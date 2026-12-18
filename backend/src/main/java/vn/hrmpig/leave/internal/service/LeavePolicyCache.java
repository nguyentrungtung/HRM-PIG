package vn.hrmpig.leave.internal.service;

import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import vn.hrmpig.leave.internal.dto.LeavePolicyResponse;
import vn.hrmpig.leave.internal.repository.LeavePolicyRepository;
import vn.hrmpig.shared.cache.CacheNames;

/**
 * Dedicated Spring Cache proxy for company annual-leave policies ({@code leave-types}, ADR-0011).
 * Callers verify company visibility before reading so cache hits never bypass RLS (ADR-0003).
 */
@Component
class LeavePolicyCache {

  private final LeavePolicyRepository policies;

  LeavePolicyCache(LeavePolicyRepository policies) {
    this.policies = policies;
  }

  @Cacheable(cacheNames = CacheNames.LEAVE_TYPES, key = "#companyId")
  LeavePolicyResponse loadPolicy(UUID companyId) {
    return policies
        .findByCompanyId(companyId)
        .map(LeavePolicyService::toResponse)
        .orElseGet(() -> LeavePolicyService.defaultResponse(companyId));
  }

  @CacheEvict(cacheNames = CacheNames.LEAVE_TYPES, key = "#companyId")
  void evict(UUID companyId) {
    // Eviction executed by Spring Cache after transaction commit (transactionAware).
  }
}
