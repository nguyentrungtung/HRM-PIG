package vn.hrmpig.advance.internal.controller;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.advance.internal.dto.AdvanceDetailResponse;
import vn.hrmpig.advance.internal.dto.AdvanceQuery;
import vn.hrmpig.advance.internal.dto.AdvanceReceiptResponse;
import vn.hrmpig.advance.internal.dto.AdvanceSettingsRequest;
import vn.hrmpig.advance.internal.dto.AdvanceSettingsResponse;
import vn.hrmpig.advance.internal.dto.AdvanceSummaryResponse;
import vn.hrmpig.advance.internal.dto.AdvanceVersionRequest;
import vn.hrmpig.advance.internal.dto.ConfirmSettlementRequest;
import vn.hrmpig.advance.internal.dto.CreateSettlementAssetRequest;
import vn.hrmpig.advance.internal.dto.DisburseAdvanceRequest;
import vn.hrmpig.advance.internal.dto.ReturnSettlementRequest;
import vn.hrmpig.advance.internal.dto.SubmitAdvanceRequest;
import vn.hrmpig.advance.internal.dto.SubmitSettlementRequest;
import vn.hrmpig.advance.internal.dto.UnsettledSummaryResponse;
import vn.hrmpig.advance.internal.service.AdvanceQueryService;
import vn.hrmpig.advance.internal.service.AdvanceService;
import vn.hrmpig.advance.internal.service.AdvanceSettingsService;
import vn.hrmpig.advance.internal.service.AdvanceSettlementService;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.shared.PageResponse;

/** REST endpoints for purchasing advances, settings, receipts, and settlements (US-54, US-55). */
@RestController
@RequestMapping("/api/v1")
class AdvanceController {

  private final AdvanceService advanceService;
  private final AdvanceQueryService queryService;
  private final AdvanceSettlementService settlementService;
  private final AdvanceSettingsService settingsService;

  AdvanceController(
      AdvanceService advanceService,
      AdvanceQueryService queryService,
      AdvanceSettlementService settlementService,
      AdvanceSettingsService settingsService) {
    this.advanceService = advanceService;
    this.queryService = queryService;
    this.settlementService = settlementService;
    this.settingsService = settingsService;
  }

  @GetMapping("/companies/{companyId}/advance-settings")
  AdvanceSettingsResponse getSettings(@PathVariable UUID companyId) {
    return settingsService.get(companyId);
  }

  @PutMapping("/companies/{companyId}/advance-settings")
  AdvanceSettingsResponse updateSettings(
      @PathVariable UUID companyId, @Valid @RequestBody AdvanceSettingsRequest request) {
    return settingsService.update(companyId, request);
  }

  @GetMapping("/companies/{companyId}/advances/unsettled-summary")
  UnsettledSummaryResponse unsettledSummary(@PathVariable UUID companyId) {
    return advanceService.myUnsettledSummary(companyId);
  }

  @GetMapping("/companies/{companyId}/advances")
  PageResponse<AdvanceSummaryResponse> list(@PathVariable UUID companyId, AdvanceQuery query) {
    return queryService.list(
        companyId, query.filter(), query.pageOrDefault(), query.sizeOrDefault());
  }

  @PostMapping("/companies/{companyId}/advances")
  @ResponseStatus(HttpStatus.CREATED)
  AdvanceDetailResponse submit(
      @PathVariable UUID companyId, @Valid @RequestBody SubmitAdvanceRequest request) {
    return advanceService.submit(companyId, request);
  }

  @GetMapping("/advances/{id}")
  AdvanceDetailResponse get(@PathVariable UUID id) {
    return queryService.get(id);
  }

  @PostMapping("/advances/{id}/cancel")
  AdvanceDetailResponse cancel(
      @PathVariable UUID id, @RequestBody(required = false) AdvanceVersionRequest body) {
    return advanceService.cancel(id, body);
  }

  @PostMapping("/advances/{id}/disburse")
  AdvanceDetailResponse disburse(
      @PathVariable UUID id, @Valid @RequestBody DisburseAdvanceRequest request) {
    return advanceService.disburse(id, request);
  }

  @PostMapping(value = "/advances/{id}/receipts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  AdvanceReceiptResponse uploadReceipt(
      @PathVariable UUID id, @RequestPart("file") MultipartFile file) {
    return settlementService.uploadReceipt(id, file);
  }

  @GetMapping("/advances/{id}/receipts/{attachmentId}")
  ResponseEntity<byte[]> readReceipt(@PathVariable UUID id, @PathVariable UUID attachmentId) {
    AttachmentFacade.AttachmentContent content = settlementService.readReceipt(id, attachmentId);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(content.contentType()))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline()
                .filename(content.filename(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(content.bytes());
  }

  @PutMapping("/advances/{id}/settlement")
  AdvanceDetailResponse submitSettlement(
      @PathVariable UUID id, @Valid @RequestBody SubmitSettlementRequest request) {
    return settlementService.submitSettlement(id, request);
  }

  @PostMapping("/advances/{id}/settlement/return")
  AdvanceDetailResponse returnSettlement(
      @PathVariable UUID id, @Valid @RequestBody ReturnSettlementRequest request) {
    return settlementService.returnSettlement(id, request);
  }

  @PostMapping("/advances/{id}/settlement/confirm")
  AdvanceDetailResponse confirmSettlement(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) ConfirmSettlementRequest request) {
    return settlementService.confirmSettlement(id, request);
  }

  @PostMapping("/advances/{id}/settlement-lines/{lineId}/asset")
  @ResponseStatus(HttpStatus.CREATED)
  AdvanceDetailResponse createAsset(
      @PathVariable UUID id,
      @PathVariable UUID lineId,
      @Valid @RequestBody CreateSettlementAssetRequest request) {
    return settlementService.createAssetFromLine(id, lineId, request);
  }
}
