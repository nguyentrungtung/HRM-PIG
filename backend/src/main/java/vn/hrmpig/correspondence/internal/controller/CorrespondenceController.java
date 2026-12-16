package vn.hrmpig.correspondence.internal.controller;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.correspondence.LetterDirection;
import vn.hrmpig.correspondence.internal.dto.AssignLetterRequest;
import vn.hrmpig.correspondence.internal.dto.AttachmentKind;
import vn.hrmpig.correspondence.internal.dto.CompleteAssignmentRequest;
import vn.hrmpig.correspondence.internal.dto.CorrespondenceAttachmentResponse;
import vn.hrmpig.correspondence.internal.dto.CreateOutgoingDraftRequest;
import vn.hrmpig.correspondence.internal.dto.CreateRegisterRequest;
import vn.hrmpig.correspondence.internal.dto.IncomingLetterDetailResponse;
import vn.hrmpig.correspondence.internal.dto.IncomingLetterQuery;
import vn.hrmpig.correspondence.internal.dto.IncomingLetterSummaryResponse;
import vn.hrmpig.correspondence.internal.dto.OutgoingActionRequest;
import vn.hrmpig.correspondence.internal.dto.OutgoingLetterDetailResponse;
import vn.hrmpig.correspondence.internal.dto.OutgoingLetterQuery;
import vn.hrmpig.correspondence.internal.dto.OutgoingLetterSummaryResponse;
import vn.hrmpig.correspondence.internal.dto.PublishOutgoingRequest;
import vn.hrmpig.correspondence.internal.dto.RegisterIncomingRequest;
import vn.hrmpig.correspondence.internal.dto.RegisterResponse;
import vn.hrmpig.correspondence.internal.dto.UpdateIncomingRequest;
import vn.hrmpig.correspondence.internal.dto.UpdateOutgoingDraftRequest;
import vn.hrmpig.correspondence.internal.dto.UpdateRegisterRequest;
import vn.hrmpig.correspondence.internal.service.CorrespondenceAttachmentService;
import vn.hrmpig.correspondence.internal.service.CorrespondenceRegisterService;
import vn.hrmpig.correspondence.internal.service.IncomingCorrespondenceService;
import vn.hrmpig.correspondence.internal.service.IncomingQueryService;
import vn.hrmpig.correspondence.internal.service.OutgoingCorrespondenceService;
import vn.hrmpig.correspondence.internal.service.OutgoingQueryService;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.shared.PageResponse;

/** REST endpoints for correspondence registers, incoming letters, outgoing letters, and scans. */
@RestController
@RequestMapping("/api/v1")
class CorrespondenceController {

  private final CorrespondenceRegisterService registerService;
  private final IncomingQueryService incomingQueryService;
  private final OutgoingQueryService outgoingQueryService;
  private final IncomingCorrespondenceService incomingService;
  private final OutgoingCorrespondenceService outgoingService;
  private final CorrespondenceAttachmentService attachmentService;

  CorrespondenceController(
      CorrespondenceRegisterService registerService,
      IncomingQueryService incomingQueryService,
      OutgoingQueryService outgoingQueryService,
      IncomingCorrespondenceService incomingService,
      OutgoingCorrespondenceService outgoingService,
      CorrespondenceAttachmentService attachmentService) {
    this.registerService = registerService;
    this.incomingQueryService = incomingQueryService;
    this.outgoingQueryService = outgoingQueryService;
    this.incomingService = incomingService;
    this.outgoingService = outgoingService;
    this.attachmentService = attachmentService;
  }

  @GetMapping("/companies/{companyId}/correspondence/registers")
  List<RegisterResponse> listRegisters(
      @PathVariable UUID companyId,
      @RequestParam(required = false) LetterDirection direction,
      @RequestParam(required = false) Integer year) {
    return registerService.list(companyId, direction, year);
  }

  @PostMapping("/companies/{companyId}/correspondence/registers")
  @ResponseStatus(HttpStatus.CREATED)
  RegisterResponse createRegister(
      @PathVariable UUID companyId, @Valid @RequestBody CreateRegisterRequest request) {
    return registerService.create(companyId, request);
  }

  @PutMapping("/correspondence/registers/{id}")
  RegisterResponse updateRegister(
      @PathVariable UUID id, @Valid @RequestBody UpdateRegisterRequest request) {
    return registerService.update(id, request);
  }

  @GetMapping("/companies/{companyId}/correspondence/incoming")
  PageResponse<IncomingLetterSummaryResponse> listIncoming(
      @PathVariable UUID companyId, IncomingLetterQuery query) {
    return incomingQueryService.list(companyId, query);
  }

  @PostMapping("/companies/{companyId}/correspondence/incoming")
  @ResponseStatus(HttpStatus.CREATED)
  IncomingLetterDetailResponse registerIncoming(
      @PathVariable UUID companyId, @Valid @RequestBody RegisterIncomingRequest request) {
    return incomingService.registerIncoming(companyId, request);
  }

  @GetMapping("/correspondence/incoming/{id}")
  IncomingLetterDetailResponse getIncoming(@PathVariable UUID id) {
    return incomingQueryService.get(id);
  }

  @PutMapping("/correspondence/incoming/{id}")
  IncomingLetterDetailResponse updateIncoming(
      @PathVariable UUID id, @Valid @RequestBody UpdateIncomingRequest request) {
    return incomingService.update(id, request);
  }

  @PostMapping("/correspondence/incoming/{id}/assign")
  IncomingLetterDetailResponse assignIncoming(
      @PathVariable UUID id, @Valid @RequestBody AssignLetterRequest request) {
    return incomingService.assign(id, request);
  }

  @PostMapping("/correspondence/incoming/{id}/assignments/{assignmentId}/complete")
  IncomingLetterDetailResponse completeAssignment(
      @PathVariable UUID id,
      @PathVariable UUID assignmentId,
      @Valid @RequestBody(required = false) CompleteAssignmentRequest request) {
    return incomingService.completeAssignment(id, assignmentId, request);
  }

  @GetMapping("/companies/{companyId}/correspondence/outgoing")
  PageResponse<OutgoingLetterSummaryResponse> listOutgoing(
      @PathVariable UUID companyId, OutgoingLetterQuery query) {
    return outgoingQueryService.list(companyId, query);
  }

  @PostMapping("/companies/{companyId}/correspondence/outgoing")
  @ResponseStatus(HttpStatus.CREATED)
  OutgoingLetterDetailResponse createOutgoingDraft(
      @PathVariable UUID companyId, @Valid @RequestBody CreateOutgoingDraftRequest request) {
    return outgoingService.createDraft(companyId, request);
  }

  @GetMapping("/correspondence/outgoing/{id}")
  OutgoingLetterDetailResponse getOutgoing(@PathVariable UUID id) {
    return outgoingQueryService.get(id);
  }

  @PutMapping("/correspondence/outgoing/{id}")
  OutgoingLetterDetailResponse updateOutgoingDraft(
      @PathVariable UUID id, @Valid @RequestBody UpdateOutgoingDraftRequest request) {
    return outgoingService.updateDraft(id, request);
  }

  @PostMapping("/correspondence/outgoing/{id}/submit")
  OutgoingLetterDetailResponse submitOutgoing(
      @PathVariable UUID id, @Valid @RequestBody(required = false) OutgoingActionRequest request) {
    return outgoingService.submit(id, request);
  }

  @PostMapping("/correspondence/outgoing/{id}/cancel")
  OutgoingLetterDetailResponse cancelOutgoing(
      @PathVariable UUID id, @Valid @RequestBody(required = false) OutgoingActionRequest request) {
    return outgoingService.cancel(id, request);
  }

  @PostMapping("/correspondence/outgoing/{id}/publish")
  OutgoingLetterDetailResponse publishOutgoing(
      @PathVariable UUID id, @Valid @RequestBody(required = false) PublishOutgoingRequest request) {
    return outgoingService.publish(id, request);
  }

  @PostMapping(
      value = "/companies/{companyId}/correspondence/attachments",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  CorrespondenceAttachmentResponse uploadAttachment(
      @PathVariable UUID companyId,
      @RequestPart("file") MultipartFile file,
      @RequestParam(required = false) AttachmentKind kind) {
    return attachmentService.upload(companyId, file, kind);
  }

  @GetMapping("/correspondence/letters/{id}/attachments/{attachmentId}")
  ResponseEntity<byte[]> readAttachment(@PathVariable UUID id, @PathVariable UUID attachmentId) {
    AttachmentFacade.AttachmentContent content = attachmentService.read(id, attachmentId);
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
}
