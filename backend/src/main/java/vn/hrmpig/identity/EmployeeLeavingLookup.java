package vn.hrmpig.identity;

import java.time.LocalDate;
import java.util.Optional;

/** SPI for employee leaving status by login e-mail (BR-41, TASK-078). */
public interface EmployeeLeavingLookup {

  /** Leaving status ({@code terminated} or scheduled {@code leavingOn}) of an employee. */
  record LeavingState(boolean terminated, LocalDate leavingOn) {

    /** True when already terminated or {@code leavingOn} is before {@code today}. */
    public boolean hasLeft(LocalDate today) {
      return terminated || (leavingOn != null && today.isAfter(leavingOn));
    }
  }

  /** Looks up the employee leaving state for {@code email}. */
  Optional<LeavingState> findByEmail(String email);
}
