package vn.hrmpig.workflow.internal.dto;

/** Optional optimistic-lock version when approving or cancelling a request. */
public record DecideRequestRequest(Long version) {}
