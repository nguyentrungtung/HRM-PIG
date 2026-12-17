package vn.hrmpig.calendar.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Create/update body of a meeting room (US-40). */
public record MeetingRoomRequest(
    @NotBlank @Size(max = 120) String name,
    @NotNull @Min(1) @Max(1000) Integer capacity,
    @Size(max = 500) String equipment,
    @Size(max = 200) String location,
    @NotNull Boolean requiresApproval,
    @NotNull Boolean active,
    Long version) {}
