package vn.hrmpig.identity.internal.dto;

import java.util.UUID;

/** Body of {@code GET /api/v1/auth/me}. */
public record MeResponse(UUID id, String email) {}
