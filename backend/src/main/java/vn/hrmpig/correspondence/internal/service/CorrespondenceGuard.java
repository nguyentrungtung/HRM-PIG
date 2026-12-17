package vn.hrmpig.correspondence.internal.service;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.correspondence.LetterStatus;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceAssignment;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceLetter;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Authorization and data-scope checks for correspondence registers, letters, and assignments. */
@Component
class CorrespondenceGuard {

  private final CurrentAccess access;

  CorrespondenceGuard(CurrentAccess access) {
    this.access = access;
  }

  CallerAccess caller() {
    return access.get().orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHENTICATED));
  }

  CallerAccess require(UUID companyId, Action action) {
    CallerAccess caller = caller();
    if (!caller.can(companyId, Feature.CORRESPONDENCE, action)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing CORRESPONDENCE:" + action);
    }
    return caller;
  }

  CallerAccess requireAny(UUID companyId, Action first, Action second) {
    CallerAccess caller = caller();
    if (!caller.can(companyId, Feature.CORRESPONDENCE, first)
        && !caller.can(companyId, Feature.CORRESPONDENCE, second)) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "Missing CORRESPONDENCE:" + first + " or " + second);
    }
    return caller;
  }

  CallerAccess requireCompanyScope(UUID companyId, Action action) {
    CallerAccess caller = require(companyId, action);
    if (!isCompanyWide(caller, companyId)) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "Company-wide correspondence permission required");
    }
    return caller;
  }

  boolean isCompanyWide(CallerAccess caller, UUID companyId) {
    return caller.reaches(companyId, null, null);
  }

  Set<UUID> reachableUnitIds(CallerAccess caller, UUID companyId) {
    if (isCompanyWide(caller, companyId)) {
      return Set.of();
    }
    CompanyReach reach = caller.scope().companies().get(companyId);
    return reach == null ? Set.of() : reach.unitIds();
  }

  boolean canViewIncoming(
      CallerAccess caller,
      CorrespondenceLetter letter,
      List<CorrespondenceAssignment> assignments) {
    return caller.can(letter.getCompanyId(), Feature.CORRESPONDENCE, Action.VIEW)
        && hasIncomingScope(caller, letter, assignments);
  }

  void checkViewIncoming(
      CallerAccess caller,
      CorrespondenceLetter letter,
      List<CorrespondenceAssignment> assignments) {
    if (!canViewIncoming(caller, letter, assignments)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to view this letter");
    }
  }

  void checkAssignIncoming(
      CallerAccess caller,
      CorrespondenceLetter letter,
      List<CorrespondenceAssignment> assignments) {
    if (!hasIncomingScope(caller, letter, assignments)) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "No right to assign this incoming letter");
    }
  }

  private boolean hasIncomingScope(
      CallerAccess caller,
      CorrespondenceLetter letter,
      List<CorrespondenceAssignment> assignments) {
    UUID companyId = letter.getCompanyId();
    if (isCompanyWide(caller, companyId)) {
      return true;
    }
    boolean isAssignee =
        assignments.stream().anyMatch(a -> a.getAssigneeAccountId().equals(caller.accountId()));
    if (isAssignee) {
      return true;
    }
    if (!caller.can(companyId, Feature.CORRESPONDENCE, Action.UPDATE)
        && reachableUnitIds(caller, companyId).isEmpty()) {
      return false;
    }
    return letter.getStatus() == LetterStatus.NEW
        || assignments.stream()
            .anyMatch(
                a -> caller.reaches(companyId, a.getAssigneeUnitId(), a.getAssigneeAccountId()));
  }

  CallerAccess requireCompleteAssignment(UUID companyId, CorrespondenceAssignment assignment) {
    CallerAccess caller = caller();
    if (assignment.getAssigneeAccountId().equals(caller.accountId())
        && caller.can(companyId, Feature.CORRESPONDENCE, Action.VIEW)) {
      return caller;
    }
    if (caller.can(companyId, Feature.CORRESPONDENCE, Action.UPDATE)
        && caller.reaches(
            companyId, assignment.getAssigneeUnitId(), assignment.getAssigneeAccountId())) {
      return caller;
    }
    throw new BusinessException(
        CommonErrorCode.FORBIDDEN, "Only the assignee or unit manager/HR may complete this turn");
  }

  boolean canViewOutgoing(CallerAccess caller, CorrespondenceLetter letter) {
    UUID companyId = letter.getCompanyId();
    if (!caller.can(companyId, Feature.CORRESPONDENCE, Action.VIEW)) {
      return false;
    }
    if (isCompanyWide(caller, companyId)) {
      return true;
    }
    return caller.reaches(companyId, letter.getAuthorUnitId(), letter.getAuthorAccountId());
  }

  void checkViewOutgoing(CallerAccess caller, CorrespondenceLetter letter) {
    if (!canViewOutgoing(caller, letter)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to view this letter");
    }
  }

  CallerAccess requireEditOutgoing(CorrespondenceLetter letter) {
    CallerAccess caller = caller();
    UUID companyId = letter.getCompanyId();
    boolean isAuthor =
        letter.getAuthorAccountId() != null
            && letter.getAuthorAccountId().equals(caller.accountId())
            && caller.can(companyId, Feature.CORRESPONDENCE, Action.CREATE);
    boolean isCompanyHr =
        caller.can(companyId, Feature.CORRESPONDENCE, Action.UPDATE)
            && isCompanyWide(caller, companyId);
    if (!isAuthor && !isCompanyHr) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "Only the author or company HR may modify this draft");
    }
    return caller;
  }
}
