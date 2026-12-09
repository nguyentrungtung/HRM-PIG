package vn.hrmpig.shared.internal.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Liveness endpoint of the public API contract ({@code GET /api/v1/health} in openapi.yaml). */
@RestController
@RequestMapping("/api/v1")
class HealthController {

  @GetMapping("/health")
  HealthResponse health() {
    return new HealthResponse("ok");
  }

  /** Response body of {@code GET /api/v1/health}. */
  record HealthResponse(String status) {}
}
