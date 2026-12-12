/**
 * Leave: annual leave policy per company, seniority and monthly accrual, carry-over expiry, manual
 * adjustments, and {@link vn.hrmpig.workflow.LeaveBalancePort} implementation (US-18, BR-13;
 * TASK-032).
 */
@ApplicationModule(
    allowedDependencies = {"shared", "organization", "identity", "employee", "workflow"})
package vn.hrmpig.leave;

import org.springframework.modulith.ApplicationModule;
