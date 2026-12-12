package vn.hrmpig.document.internal.web;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import vn.hrmpig.document.internal.dto.DocumentTypeRequest;
import vn.hrmpig.document.internal.dto.DocumentTypeResponse;
import vn.hrmpig.document.internal.dto.DownloadUrlResponse;
import vn.hrmpig.document.internal.dto.EmployeeDocumentResponse;
import vn.hrmpig.document.internal.dto.ExpiringDocumentResponse;
import vn.hrmpig.document.internal.entity.DocumentType;
import vn.hrmpig.document.internal.service.DocumentExpiryService;
import vn.hrmpig.document.internal.service.DocumentTypeService;
import vn.hrmpig.document.internal.service.EmployeeDocumentService;

/**
 * REST endpoints for document types, employee documents, preview/download, and expiry monitoring.
 */
@RestController
@RequestMapping("/api/v1")
class DocumentController {

  private final DocumentTypeService typeService;
  private final EmployeeDocumentService documentService;
  private final DocumentExpiryService expiryService;

  DocumentController(
      DocumentTypeService typeService,
      EmployeeDocumentService documentService,
      DocumentExpiryService expiryService) {
    this.typeService = typeService;
    this.documentService = documentService;
    this.expiryService = expiryService;
  }

  @GetMapping("/document-types")
  List<DocumentTypeResponse> listTypes(
      @RequestParam UUID companyId, @RequestParam(defaultValue = "false") boolean includeInactive) {
    return typeService.list(companyId, includeInactive).stream()
        .map(DocumentController::toTypeResponse)
        .toList();
  }

  @PostMapping("/document-types")
  @ResponseStatus(HttpStatus.CREATED)
  DocumentTypeResponse createType(
      @RequestParam UUID companyId, @Valid @RequestBody DocumentTypeRequest request) {
    return toTypeResponse(
        typeService.create(
            companyId,
            request.code(),
            request.name(),
            request.sensitive(),
            request.requiresExpiry()));
  }

  @PutMapping("/document-types/{id}")
  DocumentTypeResponse updateType(
      @PathVariable UUID id, @Valid @RequestBody DocumentTypeRequest request) {
    boolean active = request.active() == null || request.active();
    return toTypeResponse(
        typeService.update(
            id, request.name(), request.sensitive(), request.requiresExpiry(), active));
  }

  @DeleteMapping("/document-types/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void deleteType(@PathVariable UUID id) {
    typeService.delete(id);
  }

  @GetMapping("/employees/{employeeId}/documents")
  List<EmployeeDocumentResponse> listEmployeeDocuments(
      @PathVariable UUID employeeId, @RequestParam(required = false) UUID docTypeId) {
    return documentService.listForEmployee(employeeId, docTypeId);
  }

  @PostMapping(
      value = "/employees/{employeeId}/documents",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  EmployeeDocumentResponse uploadEmployeeDocument(
      @PathVariable UUID employeeId,
      @RequestParam UUID docTypeId,
      @RequestPart("file") MultipartFile file,
      @RequestParam(required = false) LocalDate issuedDate,
      @RequestParam(required = false) LocalDate expiresAt,
      @RequestParam(required = false) String note) {
    return documentService.upload(employeeId, docTypeId, file, issuedDate, expiresAt, note);
  }

  @GetMapping("/documents/{id}/download-url")
  DownloadUrlResponse downloadUrl(@PathVariable UUID id) {
    return documentService.downloadUrl(id);
  }

  @GetMapping("/documents/{id}/content")
  ResponseEntity<byte[]> content(@PathVariable UUID id) {
    EmployeeDocumentService.FileContent payload = documentService.content(id);
    ContentDisposition disposition =
        (payload.previewable() ? ContentDisposition.inline() : ContentDisposition.attachment())
            .filename(payload.filename(), StandardCharsets.UTF_8)
            .build();
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(payload.contentType()))
        .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
        .body(payload.bytes());
  }

  @DeleteMapping("/documents/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void deleteDocument(@PathVariable UUID id) {
    documentService.delete(id);
  }

  @GetMapping("/documents/expiring")
  List<ExpiringDocumentResponse> listExpiring(
      @RequestParam UUID companyId, @RequestParam(defaultValue = "30") int days) {
    return expiryService.listExpiring(companyId, days);
  }

  private static DocumentTypeResponse toTypeResponse(DocumentType type) {
    return new DocumentTypeResponse(
        type.getId(),
        type.getCompanyId(),
        type.getCode(),
        type.getName(),
        type.isSensitive(),
        type.isRequiresExpiry(),
        type.isActive());
  }
}
