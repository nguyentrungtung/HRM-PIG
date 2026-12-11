package vn.hrmpig.workflow.internal.dto;

import java.util.List;

/**
 * A previewed route.
 *
 * @param steps one per configured step, in order
 */
public record RoutePreviewResponse(List<PreviewStepResponse> steps) {}
