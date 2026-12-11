package vn.hrmpig.identity.internal.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Create an account in a company with its one role and send its activation e-mail (US-09 AC1,
 * TASK-057).
 *
 * @param email login e-mail, unique in the whole system (BR-04)
 * @param roleId the role in the company on the path
 * @param unitId required for a UNIT-scoped role (a unit of the company), ignored otherwise
 */
public record CompanyAccountRequest(
    @NotBlank @Email @Size(max = 254) String email, @NotNull UUID roleId, UUID unitId) {

  /** The requested role as an assignment. */
  public AssignmentDto assignment() {
    return new AssignmentDto(roleId, unitId);
  }
}
