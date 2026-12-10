package vn.hrmpig.employee.internal.entity;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/** Collects the names of the fields an edit really changed (BR-20). */
final class Changes {

  private final Set<EmployeeField> fields = EnumSet.noneOf(EmployeeField.class);

  /** Returns {@code next}, noting {@code field} when it differs from {@code current}. */
  <T> T set(EmployeeField field, T current, T next) {
    if (!Objects.equals(current, next)) {
      fields.add(field);
    }
    return next;
  }

  /** Notes {@code field} when {@code changed}. */
  void mark(EmployeeField field, boolean changed) {
    if (changed) {
      fields.add(field);
    }
  }

  Set<EmployeeField> fields() {
    return EnumSet.copyOf(fields);
  }
}
