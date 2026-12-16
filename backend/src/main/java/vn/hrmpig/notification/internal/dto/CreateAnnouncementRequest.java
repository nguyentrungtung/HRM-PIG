package vn.hrmpig.notification.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.notification.internal.entity.AnnouncementTargetType;

/** Request payload for publishing an internal announcement (US-17). */
public record CreateAnnouncementRequest(
    @NotBlank @Size(max = 200) String title,
    @NotBlank @Size(max = 10000) String content,
    @NotNull AnnouncementTargetType targetType,
    UUID targetUnitId,
    @Size(max = 5) List<UUID> attachmentIds) {}
