package vn.hrmpig.employee.internal.entity;

/** Kinds of custom field (BR-07). */
public enum CustomFieldType {
  /** Free text up to 500 characters. */
  TEXT,
  /** A decimal number. */
  NUMBER,
  /** An ISO date. */
  DATE,
  /** One of the field's options. */
  SELECT
}
