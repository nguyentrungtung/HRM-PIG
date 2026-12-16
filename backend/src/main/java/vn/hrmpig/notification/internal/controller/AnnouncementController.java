package vn.hrmpig.notification.internal.controller;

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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.notification.internal.dto.AnnouncementAttachmentResponse;
import vn.hrmpig.notification.internal.dto.AnnouncementDetailResponse;
import vn.hrmpig.notification.internal.dto.AnnouncementResponse;
import vn.hrmpig.notification.internal.dto.CreateAnnouncementRequest;
import vn.hrmpig.notification.internal.service.AnnouncementQueryService;
import vn.hrmpig.notification.internal.service.AnnouncementService;
import vn.hrmpig.shared.PageResponse;

/** REST endpoints for internal company and unit announcements (US-17). */
@RestController
@RequestMapping("/api/v1")
class AnnouncementController {

  private final AnnouncementService service;
  private final AnnouncementQueryService queries;

  AnnouncementController(AnnouncementService service, AnnouncementQueryService queries) {
    this.service = service;
    this.queries = queries;
  }

  @PostMapping(
      value = "/companies/{companyId}/announcements/attachments",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  AnnouncementAttachmentResponse uploadAttachment(
      @PathVariable UUID companyId, @RequestPart("file") MultipartFile file) {
    return service.uploadAttachment(companyId, file);
  }

  @GetMapping("/companies/{companyId}/announcements")
  PageResponse<AnnouncementResponse> list(
      @PathVariable UUID companyId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return queries.list(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/announcements")
  @ResponseStatus(HttpStatus.CREATED)
  AnnouncementDetailResponse publish(
      @PathVariable UUID companyId, @Valid @RequestBody CreateAnnouncementRequest request) {
    return service.publish(companyId, request);
  }

  @GetMapping("/announcements/{id}")
  AnnouncementDetailResponse get(@PathVariable UUID id) {
    return queries.get(id);
  }

  @GetMapping("/announcements/{id}/attachments/{attachmentId}")
  ResponseEntity<byte[]> downloadAttachment(
      @PathVariable UUID id, @PathVariable UUID attachmentId) {
    AttachmentFacade.AttachmentContent content = queries.downloadAttachment(id, attachmentId);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(content.contentType()))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(content.filename(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(content.bytes());
  }
}
