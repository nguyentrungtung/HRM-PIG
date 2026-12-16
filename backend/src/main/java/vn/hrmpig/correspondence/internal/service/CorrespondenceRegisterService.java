package vn.hrmpig.correspondence.internal.service;

import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.correspondence.LetterDirection;
import vn.hrmpig.correspondence.internal.dto.CreateRegisterRequest;
import vn.hrmpig.correspondence.internal.dto.RegisterResponse;
import vn.hrmpig.correspondence.internal.dto.UpdateRegisterRequest;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceRegister;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceRegisterRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/** Manages annual incoming/outgoing correspondence registers (BR-34, BR-35). */
@Service
public class CorrespondenceRegisterService {

  private static final UUID NO_ID = new UUID(0L, 0L);

  private final CorrespondenceRegisterRepository registers;
  private final OrganizationFacade orgs;
  private final CorrespondenceGuard guard;
  private final CorrespondenceAudit audit;

  CorrespondenceRegisterService(
      CorrespondenceRegisterRepository registers,
      OrganizationFacade orgs,
      CorrespondenceGuard guard,
      CorrespondenceAudit audit) {
    this.registers = registers;
    this.orgs = orgs;
    this.guard = guard;
    this.audit = audit;
  }

  /** Lists registers of {@code companyId}, optionally filtered by direction and year. */
  @Transactional(readOnly = true)
  public List<RegisterResponse> list(UUID companyId, LetterDirection direction, Integer year) {
    checkCompany(companyId);
    guard.require(companyId, Action.VIEW);
    List<CorrespondenceRegister> found =
        direction != null && year != null
            ? registers.findByCompanyIdAndDirectionAndYearOrderByNameAsc(companyId, direction, year)
            : registers.findByCompanyIdOrderByYearDescDirectionAscNameAsc(companyId).stream()
                .filter(r -> direction == null || r.getDirection() == direction)
                .filter(r -> year == null || r.getYear() == year)
                .toList();
    return found.stream().map(CorrespondenceMapper::toRegister).toList();
  }

  /** Creates a new correspondence register for a company, direction, and year. */
  @Transactional
  public RegisterResponse create(UUID companyId, CreateRegisterRequest request) {
    checkCompany(companyId);
    CallerAccess caller = guard.requireCompanyScope(companyId, Action.CREATE);
    String name = request.name().strip();
    String code = CorrespondenceRules.trimToNull(request.code());
    int year = request.year();
    if (registers.existsByCompanyIdAndDirectionAndYearAndNameIgnoreCaseAndIdNot(
        companyId, request.direction(), year, name, NO_ID)) {
      throw duplicateName();
    }
    boolean isDefault = Boolean.TRUE.equals(request.isDefault());
    if (isDefault) {
      clearExistingDefault(companyId, request.direction(), year, NO_ID);
    }
    CorrespondenceRegister saved =
        save(
            new CorrespondenceRegister(
                orgs.groupId(),
                companyId,
                new CorrespondenceRegister.RegisterSpec(
                    request.direction(), name, code, year, isDefault)));
    audit.register(
        companyId, caller, AuditAction.CREATE, saved.getId(), "name", "direction", "year");
    return CorrespondenceMapper.toRegister(saved);
  }

  /** Updates mutable register settings (name, code, active, default) with optimistic locking. */
  @Transactional
  public RegisterResponse update(UUID id, UpdateRegisterRequest request) {
    CorrespondenceRegister register = lockById(id);
    final CallerAccess caller = guard.requireCompanyScope(register.getCompanyId(), Action.UPDATE);
    StaleEdits.check(request.version(), register.getVersion());
    String name = request.name().strip();
    String code = CorrespondenceRules.trimToNull(request.code());
    if (registers.existsByCompanyIdAndDirectionAndYearAndNameIgnoreCaseAndIdNot(
        register.getCompanyId(), register.getDirection(), register.getYear(), name, id)) {
      throw duplicateName();
    }
    boolean active = Boolean.TRUE.equals(request.active());
    boolean isDefault = active && Boolean.TRUE.equals(request.isDefault());
    if (isDefault) {
      clearExistingDefault(
          register.getCompanyId(), register.getDirection(), register.getYear(), id);
    }
    register.update(name, code, active, isDefault);
    CorrespondenceRegister saved = save(register);
    audit.register(
        register.getCompanyId(),
        caller,
        AuditAction.UPDATE,
        saved.getId(),
        "name",
        "code",
        "active",
        "isDefault");
    return CorrespondenceMapper.toRegister(saved);
  }

  CorrespondenceRegister lockForDirection(
      UUID companyId, UUID registerId, LetterDirection expected) {
    CorrespondenceRegister register =
        registers
            .findForUpdateById(registerId)
            .filter(r -> r.getCompanyId().equals(companyId))
            .orElseThrow(CorrespondenceRegisterService::notFound);
    return validateDirectionAndActive(register, expected);
  }

  CorrespondenceRegister requireValidForDirection(
      UUID companyId, UUID registerId, LetterDirection expected) {
    CorrespondenceRegister register =
        registers
            .findById(registerId)
            .filter(r -> r.getCompanyId().equals(companyId))
            .orElseThrow(CorrespondenceRegisterService::notFound);
    return validateDirectionAndActive(register, expected);
  }

  private static CorrespondenceRegister validateDirectionAndActive(
      CorrespondenceRegister register, LetterDirection expected) {
    if (register.getDirection() != expected) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_REGISTER_DIRECTION_MISMATCH,
          "Register direction does not match letter direction");
    }
    if (!register.isActive()) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_REGISTER_INACTIVE, "Register is inactive");
    }
    return register;
  }

  CorrespondenceRegister lockById(UUID id) {
    return registers.findForUpdateById(id).orElseThrow(CorrespondenceRegisterService::notFound);
  }

  private void clearExistingDefault(
      UUID companyId, LetterDirection direction, int year, UUID exceptId) {
    registers
        .findByCompanyIdAndDirectionAndYearAndIsDefaultTrueAndActiveTrue(companyId, direction, year)
        .filter(existing -> !existing.getId().equals(exceptId))
        .ifPresent(existing -> {
          existing.clearDefault();
          registers.saveAndFlush(existing);
        });
  }

  private CorrespondenceRegister save(CorrespondenceRegister register) {
    try {
      return registers.saveAndFlush(register);
    } catch (DataIntegrityViolationException ex) {
      String msg = String.valueOf(ex.getMostSpecificCause().getMessage());
      if (msg.contains("uq_cor_register_name")) {
        throw duplicateName();
      }
      throw ex;
    }
  }

  private void checkCompany(UUID companyId) {
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }

  private static BusinessException notFound() {
    return new BusinessException(
        CorrespondenceErrorCode.COR_REGISTER_NOT_FOUND, "Register not found");
  }

  private static BusinessException duplicateName() {
    return new BusinessException(
        CorrespondenceErrorCode.COR_REGISTER_NAME_EXISTS,
        "Another register in this company, direction, and year already has this name");
  }
}
