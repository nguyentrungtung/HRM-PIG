package vn.hrmpig.correspondence.internal.dto;

import java.util.UUID;

/** Request payload to publish a numbered outgoing letter with a signed scan attachment. */
public record PublishOutgoingRequest(UUID scanAttachmentId, Long version) {}
