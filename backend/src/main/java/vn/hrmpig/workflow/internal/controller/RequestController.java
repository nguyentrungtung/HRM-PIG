package vn.hrmpig.workflow.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.workflow.internal.dto.DecideRequestRequest;
import vn.hrmpig.workflow.internal.dto.RejectRequestRequest;
import vn.hrmpig.workflow.internal.dto.RequestResponse;
import vn.hrmpig.workflow.internal.dto.RequestSummaryResponse;
import vn.hrmpig.workflow.internal.dto.RevokeRequestRequest;
import vn.hrmpig.workflow.internal.dto.SubmitRequestRequest;
import vn.hrmpig.workflow.internal.service.RequestDecisionService;
import vn.hrmpig.workflow.internal.service.RequestQueries;
import vn.hrmpig.workflow.internal.service.RequestRevokeService;
import vn.hrmpig.workflow.internal.service.RequestService;

/** Requests and approvals (US-13, US-14); contract in docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class RequestController {

  private final RequestService requests;
  private final RequestQueries queries;
  private final RequestDecisionService decisions;
  private final RequestRevokeService revokes;

  RequestController(
      RequestService requests,
      RequestQueries queries,
      RequestDecisionService decisions,
      RequestRevokeService revokes) {
    this.requests = requests;
    this.queries = queries;
    this.decisions = decisions;
    this.revokes = revokes;
  }

  @PostMapping("/companies/{companyId}/requests")
  ResponseEntity<RequestResponse> submit(
      @PathVariable UUID companyId, @Valid @RequestBody SubmitRequestRequest body) {
    RequestResponse created = requests.submit(companyId, body);
    return ResponseEntity.created(URI.create("/api/v1/requests/" + created.id())).body(created);
  }

  @GetMapping("/companies/{companyId}/requests/mine")
  PageResponse<RequestSummaryResponse> mine(
      @PathVariable UUID companyId,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return queries.mine(companyId, status, page, size);
  }

  @GetMapping("/companies/{companyId}/requests/pending-approval")
  PageResponse<RequestSummaryResponse> pendingApproval(
      @PathVariable UUID companyId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return queries.pendingApproval(companyId, page, size);
  }

  @GetMapping("/requests/{id}")
  RequestResponse get(@PathVariable UUID id) {
    return queries.get(id);
  }

  @PostMapping("/requests/{id}/approve")
  RequestResponse approve(
      @PathVariable UUID id, @RequestBody(required = false) DecideRequestRequest body) {
    return decisions.approve(id, body);
  }

  @PostMapping("/requests/{id}/reject")
  RequestResponse reject(@PathVariable UUID id, @Valid @RequestBody RejectRequestRequest body) {
    return decisions.reject(id, body);
  }

  @PostMapping("/requests/{id}/revoke")
  RequestResponse revoke(@PathVariable UUID id, @Valid @RequestBody RevokeRequestRequest body) {
    return revokes.revoke(id, body);
  }

  @PostMapping("/requests/{id}/cancel")
  RequestResponse cancel(
      @PathVariable UUID id, @RequestBody(required = false) DecideRequestRequest body) {
    return decisions.cancel(id, body);
  }
}
