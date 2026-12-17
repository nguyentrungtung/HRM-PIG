package vn.hrmpig.correspondence.internal.dto;

/** Optional optimistic lock version payload for submit/cancel actions. */
public record OutgoingActionRequest(Long version) {}
