package vn.hrmpig.employee.internal.entity;

import java.util.EnumSet;
import java.util.Set;

/** Names of record fields written to the audit log (BR-20): never their values. */
public enum EmployeeField {
  FULL_NAME,
  DATE_OF_BIRTH,
  GENDER,
  NATIONAL_ID,
  PHONE,
  EMAIL,
  HIRE_DATE,
  UNIT,
  MANAGER,
  JOB_TITLE,
  ATTENDANCE_CODE,
  ADDRESS,
  TAX_CODE,
  SOCIAL_INSURANCE_NO,
  BANK_ACCOUNT,
  BANK_NAME,
  EMERGENCY_CONTACT,
  DEPENDENTS,
  DEPENDENT_TAX_CODE,
  EDUCATION,
  CUSTOM_VALUES,
  /** Last working day and reason (TASK-023). */
  LEAVING,
  /** Working state (left on the last working day, TASK-023). */
  STATUS,
  /** Record pseudonymized past company retention (US-52, TASK-073). */
  PSEUDONYM;

  /** Fields that are encrypted and masked (BR-03). */
  public static final Set<EmployeeField> SENSITIVE =
      EnumSet.of(NATIONAL_ID, TAX_CODE, SOCIAL_INSURANCE_NO, BANK_ACCOUNT, DEPENDENT_TAX_CODE);
}
