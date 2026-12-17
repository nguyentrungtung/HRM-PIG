package vn.hrmpig.correspondence.internal.dto;

import jakarta.validation.constraints.Size;

/** Request payload to complete an incoming letter assignment turn. */
public record CompleteAssignmentRequest(@Size(max = 1000) String resultNote) {}
