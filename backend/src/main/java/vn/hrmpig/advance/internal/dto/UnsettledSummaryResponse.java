package vn.hrmpig.advance.internal.dto;

/** Count and total disbursed amount of the caller's unsettled advances. */
public record UnsettledSummaryResponse(int count, long totalDisbursed) {}
