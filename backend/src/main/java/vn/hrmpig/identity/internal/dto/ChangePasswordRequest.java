package vn.hrmpig.identity.internal.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/auth/password} (US-49 AC1). The length rule of the new password is
 * checked by the password policy, so every refusal carries a {@code reason}.
 *
 * @param currentPassword the password in use now
 * @param newPassword the password to set (BR-39)
 */
public record ChangePasswordRequest(
    @NotNull @Size(max = 256) String currentPassword,
    @NotNull @Size(max = 256) String newPassword) {

  @Override
  public String toString() {
    return "ChangePasswordRequest[currentPassword=***, newPassword=***]"; // never log credentials
  }
}
