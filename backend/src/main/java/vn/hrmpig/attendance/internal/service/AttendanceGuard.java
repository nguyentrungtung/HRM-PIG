package vn.hrmpig.attendance.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Per-company authorization checks for shifts, holidays and shift assignments (TASK-032 Q4). */
@Component
public class AttendanceGuard {

  private final CurrentAccess currentAccess;

  AttendanceGuard(CurrentAccess currentAccess) {
    this.currentAccess = currentAccess;
  }

  /** Returns the signed-in caller or throws 401. */
  public CallerAccess caller() {
    return currentAccess
        .get()
        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHENTICATED));
  }

  /** Ensures the caller may view attendance config of {@code companyId}. */
  public void checkView(UUID companyId) {
    if (!caller().can(companyId, Feature.ATTENDANCE, Action.VIEW)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to view attendance config");
    }
  }

  /** Ensures the caller may manage attendance config of {@code companyId}. */
  public void checkManage(UUID companyId) {
    if (!caller().can(companyId, Feature.ATTENDANCE, Action.UPDATE)) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "No right to configure attendance schedules");
    }
  }

  /** Ensures the caller may delete attendance config of {@code companyId}. */
  public void checkDelete(UUID companyId) {
    if (!caller().can(companyId, Feature.ATTENDANCE, Action.DELETE)) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "No right to delete attendance schedules");
    }
  }

  /** Ensures the caller may see timesheets of {@code companyId} (AC30); rows still follow scope. */
  public void checkTimesheetView(UUID companyId) {
    if (!caller().can(companyId, Feature.TIMESHEETS, Action.VIEW)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to view timesheets");
    }
  }

  /** Ensures the caller may compute and edit timesheets of {@code companyId}. */
  public void checkTimesheetUpdate(UUID companyId) {
    if (!caller().can(companyId, Feature.TIMESHEETS, Action.UPDATE)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to edit timesheets");
    }
  }
}
