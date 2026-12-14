package vn.hrmpig.document.internal.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.document.internal.dto.DownloadUrlResponse;
import vn.hrmpig.document.internal.dto.LibraryDocumentResponse;
import vn.hrmpig.document.internal.dto.LibraryVersionResponse;
import vn.hrmpig.document.internal.service.DocumentTrashService;
import vn.hrmpig.document.internal.service.EmployeeDocumentService.FileContent;
import vn.hrmpig.document.internal.service.LibraryDocumentService;

/**
 * REST endpoints for company library documents, version history, and 30-day trash (US-26, US-27).
 */
@RestController
@RequestMapping("/api/v1")
class LibraryDocumentController {

  private final LibraryDocumentService libraryService;
  private final DocumentTrashService trashService;

  LibraryDocumentController(
      LibraryDocumentService libraryService, DocumentTrashService trashService) {
    this.libraryService = libraryService;
    this.trashService = trashService;
  }

  @GetMapping("/document-folders/{folderId}/documents")
  List<LibraryDocumentResponse> listInFolder(
      @PathVariable UUID folderId, @RequestParam(required = false) String q) {
    return libraryService.listInFolder(folderId, q);
  }

  @PostMapping(
      value = "/document-folders/{folderId}/documents",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  LibraryDocumentResponse upload(
      @PathVariable UUID folderId, @RequestPart("file") MultipartFile file) {
    return libraryService.upload(folderId, file);
  }

  @GetMapping("/library-documents/search")
  List<LibraryDocumentResponse> search(
      @RequestParam UUID companyId, @RequestParam(required = false) String q) {
    return libraryService.searchInCompany(companyId, q);
  }

  @GetMapping("/library-documents/trash")
  List<LibraryDocumentResponse> trash(@RequestParam UUID companyId) {
    return trashService.listTrash(companyId);
  }

  @GetMapping("/library-documents/{documentId}/versions")
  List<LibraryVersionResponse> versions(@PathVariable UUID documentId) {
    return libraryService.versions(documentId);
  }

  @PostMapping("/library-documents/{documentId}/versions/{versionNumber}/restore")
  LibraryDocumentResponse restoreVersion(
      @PathVariable UUID documentId, @PathVariable int versionNumber) {
    return libraryService.restoreVersion(documentId, versionNumber);
  }

  @GetMapping("/library-documents/{documentId}/download-url")
  DownloadUrlResponse downloadUrl(
      @PathVariable UUID documentId, @RequestParam(required = false) Integer version) {
    return libraryService.downloadUrl(documentId, version);
  }

  @GetMapping("/library-documents/{documentId}/content")
  ResponseEntity<Resource> content(
      @PathVariable UUID documentId, @RequestParam(required = false) Integer version) {
    FileContent content = libraryService.content(documentId, version);
    ContentDisposition disposition =
        ContentDisposition.builder(content.previewable() ? "inline" : "attachment")
            .filename(content.filename(), StandardCharsets.UTF_8)
            .build();
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
        .contentType(MediaType.parseMediaType(content.contentType()))
        .contentLength(content.size())
        .body(new InputStreamResource(content.stream()));
  }

  @DeleteMapping("/library-documents/{documentId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void moveToTrash(@PathVariable UUID documentId) {
    trashService.moveToTrash(documentId);
  }

  @PostMapping("/library-documents/{documentId}/restore")
  LibraryDocumentResponse restoreFromTrash(@PathVariable UUID documentId) {
    return trashService.restoreFromTrash(documentId);
  }

  @DeleteMapping("/library-documents/{documentId}/permanent")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void purgePermanent(@PathVariable UUID documentId) {
    trashService.purgeNow(documentId);
  }
}
