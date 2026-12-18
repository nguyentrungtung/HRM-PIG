package vn.hrmpig.leave.internal.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.leave.internal.dto.LeavePolicyRequest;
import vn.hrmpig.leave.internal.dto.LeavePolicyResponse;
import vn.hrmpig.leave.internal.entity.LeavePolicy;
import vn.hrmpig.leave.internal.entity.LeavePolicySettings;
import vn.hrmpig.leave.internal.repository.LeavePolicyRepository;
import vn.hrmpig.leave.internal.service.LeaveCalculator.PolicySpec;
import vn.hrmpig.organization.CompanyCreated;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/** Manages company annual-leave policies and seeds defaults for every company (US-18, BR-13). */
@Service
public class LeavePolicyService implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(LeavePolicyService.class);

  private final LeavePolicyRepository policies;
  private final LeavePolicyCache cache;
  private final OrganizationFacade organization;
  private final CurrentTenant currentTenant;
  private final TransactionTemplate transaction;
  private final LeaveGuard guard;
  private final EntityManager entityManager;

  /**
   * Wires repositories, cache proxy, tenant context, authorization guard and JPA entity manager.
   */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public LeavePolicyService(
      LeavePolicyRepository policies,
      LeavePolicyCache cache,
      OrganizationFacade organization,
      CurrentTenant currentTenant,
      TransactionTemplate transaction,
      LeaveGuard guard,
      EntityManager entityManager) {
    this.policies = policies;
    this.cache = cache;
    this.organization = organization;
    this.currentTenant = currentTenant;
    this.transaction = transaction;
    this.guard = guard;
    this.entityManager = entityManager;
  }

  /** Creates the default statutory policy in the same transaction as the new company. */
  @EventListener
  public void onCompanyCreated(CompanyCreated event) {
    ensureDefault(event.groupId(), event.companyId());
  }

  @Override
  public void run(ApplicationArguments args) {
    UUID groupId = organization.groupId();
    currentTenant.runAs(
        TenantContext.wholeGroup(groupId),
        () ->
            transaction.executeWithoutResult(
                status -> organization.companyIds().forEach(id -> ensureDefault(groupId, id))));
  }

  /** Reads the company's leave policy (requires {@code ATTENDANCE:VIEW}; RLS checked first). */
  @Transactional(readOnly = true)
  public LeavePolicyResponse get(UUID companyId) {
    guard.checkView(companyId);
    checkCompanyVisible(companyId);
    return cache.loadPolicy(companyId);
  }

  /** Updates the company's leave policy (requires {@code ATTENDANCE:UPDATE}). */
  @Transactional
  public LeavePolicyResponse update(UUID companyId, LeavePolicyRequest request) {
    guard.checkManage(companyId);
    checkCompanyVisible(companyId);
    validate(request);
    LeavePolicy policy =
        policies
            .findByCompanyId(companyId)
            .map(existing -> applyExisting(existing, request))
            .orElseGet(() -> createCustom(companyId, request));
    LeavePolicyResponse updated = toResponse(policies.saveAndFlush(policy));
    cache.evict(companyId);
    return updated;
  }

  /** Internal helper returning the active {@link PolicySpec} of a company. */
  @Transactional(readOnly = true)
  public PolicySpec specFor(UUID companyId) {
    if (!organization.companyVisible(companyId)) {
      return PolicySpec.DEFAULT;
    }
    LeavePolicyResponse policy = cache.loadPolicy(companyId);
    return new PolicySpec(
        policy.baseDays(),
        policy.seniorityBonusDays(),
        policy.seniorityStepYears(),
        policy.accrueMonthly(),
        policy.carryOverExpiryMonth(),
        policy.carryOverExpiryDay());
  }

  private LeavePolicy applyExisting(LeavePolicy existing, LeavePolicyRequest request) {
    StaleEdits.check(request.version(), existing.getVersion());
    entityManager.lock(existing, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
    existing.apply(toSettings(request));
    return existing;
  }

  private LeavePolicy createCustom(UUID companyId, LeavePolicyRequest request) {
    StaleEdits.check(request.version(), 0L);
    return new LeavePolicy(organization.groupId(), companyId, toSettings(request));
  }

  private void ensureDefault(UUID groupId, UUID companyId) {
    if (policies.findByCompanyId(companyId).isPresent()) {
      return;
    }
    PolicySpec def = PolicySpec.DEFAULT;
    policies.save(
        new LeavePolicy(
            groupId,
            companyId,
            new LeavePolicySettings(
                def.baseDays(),
                def.seniorityBonusDays(),
                def.seniorityStepYears(),
                def.accrueMonthly(),
                def.carryOverExpiryMonth(),
                def.carryOverExpiryDay())));
    cache.evict(companyId);
    LOG.info("Default leave policy created for company {}", companyId);
  }

  UUID groupId() {
    return organization.groupId();
  }

  void checkCompanyVisible(UUID companyId) {
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }

  private static LeavePolicySettings toSettings(LeavePolicyRequest request) {
    return new LeavePolicySettings(
        request.baseDays(),
        request.seniorityBonusDays(),
        request.seniorityStepYears(),
        request.accrueMonthly(),
        request.carryOverExpiryMonth(),
        request.carryOverExpiryDay());
  }

  private static void validate(LeavePolicyRequest request) {
    if (!LeaveCalculator.isHalfDayMultiple(request.baseDays())
        || !LeaveCalculator.isHalfDayMultiple(request.seniorityBonusDays())) {
      throw new BusinessException(LeaveErrorCode.INVALID_HALF_DAY_STEP);
    }
    if (!LeaveCalculator.isValidMonthDay(
        request.carryOverExpiryMonth(), request.carryOverExpiryDay())) {
      throw new BusinessException(LeaveErrorCode.INVALID_EXPIRY_DATE);
    }
  }

  static LeavePolicyResponse toResponse(LeavePolicy policy) {
    return new LeavePolicyResponse(
        policy.getCompanyId(),
        policy.getBaseDays(),
        policy.getSeniorityBonusDays(),
        policy.getSeniorityStepYears(),
        policy.isAccrueMonthly(),
        policy.getCarryOverExpiryMonth(),
        policy.getCarryOverExpiryDay(),
        policy.getVersion());
  }

  static LeavePolicyResponse defaultResponse(UUID companyId) {
    PolicySpec def = PolicySpec.DEFAULT;
    return new LeavePolicyResponse(
        companyId,
        def.baseDays(),
        def.seniorityBonusDays(),
        def.seniorityStepYears(),
        def.accrueMonthly(),
        def.carryOverExpiryMonth(),
        def.carryOverExpiryDay(),
        0L);
  }
}
