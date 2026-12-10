package vn.hrmpig.identity.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Create an account and send its activation e-mail (US-09 AC1).
 *
 * @param email login e-mail, unique in the whole system (BR-04)
 * @param assignments at least one role
 */
public record AccountRequest(
    @NotBlank @Email @Size(max = 254) String email,
    @NotEmpty @Size(max = 20) List<@NotNull @Valid AssignmentDto> assignments) {}
