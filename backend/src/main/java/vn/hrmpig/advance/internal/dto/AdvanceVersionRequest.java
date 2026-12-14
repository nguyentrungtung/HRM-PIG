package vn.hrmpig.advance.internal.dto;

/** Optional optimistic lock version on simple state-change actions. */
public record AdvanceVersionRequest(Long version) {}
