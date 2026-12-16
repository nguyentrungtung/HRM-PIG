package vn.hrmpig.calendar.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Create/update body of a room booking (US-40, BR-33). */
public record RoomBookingRequest(
    @NotNull UUID roomId,
    @NotBlank @Size(max = 200) String title,
    @Size(max = 2000) String description,
    @NotNull Instant startAt,
    @NotNull Instant endAt,
    @Size(max = 100) List<UUID> attendeeEmployeeIds,
    Long version) {}
