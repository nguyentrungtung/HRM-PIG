package vn.hrmpig.workflow.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.workflow.internal.dto.RequestTypeFilter;
import vn.hrmpig.workflow.internal.dto.RequestTypeRequest;
import vn.hrmpig.workflow.internal.dto.RequestTypeResponse;
import vn.hrmpig.workflow.internal.dto.RoutePreviewRequest;
import vn.hrmpig.workflow.internal.dto.RoutePreviewResponse;
import vn.hrmpig.workflow.internal.service.RequestTypeService;
import vn.hrmpig.workflow.internal.service.RoutePreviewService;

/**
 * Request types and their routes (US-11, US-12); contract in docs/api/openapi.yaml. Rights are
 * checked per company in the service (TASK-026).
 */
@RestController
@RequestMapping("/api/v1")
class RequestTypeController {

  private final RequestTypeService types;
  private final RoutePreviewService previews;

  RequestTypeController(RequestTypeService types, RoutePreviewService previews) {
    this.types = types;
    this.previews = previews;
  }

  @GetMapping("/companies/{companyId}/request-types")
  List<RequestTypeResponse> list(@PathVariable UUID companyId, RequestTypeFilter filter) {
    return types.list(companyId, filter.status());
  }

  @PostMapping("/companies/{companyId}/request-types")
  ResponseEntity<RequestTypeResponse> create(
      @PathVariable UUID companyId, @Valid @RequestBody RequestTypeRequest body) {
    RequestTypeResponse created = types.create(companyId, body);
    return ResponseEntity.created(URI.create("/api/v1/request-types/" + created.id()))
        .body(created);
  }

  @GetMapping("/request-types/{id}")
  RequestTypeResponse get(@PathVariable UUID id) {
    return types.get(id);
  }

  @PutMapping("/request-types/{id}")
  RequestTypeResponse update(@PathVariable UUID id, @Valid @RequestBody RequestTypeRequest body) {
    return types.update(id, body);
  }

  @PostMapping("/request-types/{id}/activate")
  RequestTypeResponse activate(@PathVariable UUID id) {
    return types.activate(id);
  }

  @PostMapping("/request-types/{id}/deactivate")
  RequestTypeResponse deactivate(@PathVariable UUID id) {
    return types.deactivate(id);
  }

  @DeleteMapping("/request-types/{id}")
  ResponseEntity<Void> delete(@PathVariable UUID id) {
    types.delete(id);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/request-types/{id}/route-preview")
  RoutePreviewResponse previewRoute(
      @PathVariable UUID id, @Valid @RequestBody RoutePreviewRequest body) {
    return previews.preview(id, body);
  }
}
