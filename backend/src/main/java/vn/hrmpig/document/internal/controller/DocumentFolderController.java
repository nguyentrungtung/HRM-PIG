package vn.hrmpig.document.internal.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.document.internal.dto.FolderPermissionsRequest;
import vn.hrmpig.document.internal.dto.FolderPermissionsResponse;
import vn.hrmpig.document.internal.dto.FolderRequest;
import vn.hrmpig.document.internal.dto.FolderTreeResponse;
import vn.hrmpig.document.internal.service.DocumentFolderService;
import vn.hrmpig.document.internal.service.FolderAclService;

/** REST endpoints for company document folders and their ACLs (US-26, BR-24). */
@RestController
@RequestMapping("/api/v1/document-folders")
class DocumentFolderController {

  private final DocumentFolderService folderService;
  private final FolderAclService aclService;

  DocumentFolderController(DocumentFolderService folderService, FolderAclService aclService) {
    this.folderService = folderService;
    this.aclService = aclService;
  }

  @GetMapping
  List<FolderTreeResponse> tree(@RequestParam UUID companyId) {
    return folderService.tree(companyId);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  FolderTreeResponse create(@Valid @RequestBody FolderRequest request) {
    return folderService.create(request);
  }

  @PutMapping("/{folderId}")
  FolderTreeResponse update(
      @PathVariable UUID folderId, @Valid @RequestBody FolderRequest request) {
    return folderService.update(folderId, request);
  }

  @DeleteMapping("/{folderId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@PathVariable UUID folderId) {
    folderService.delete(folderId);
  }

  @GetMapping("/{folderId}/permissions")
  FolderPermissionsResponse getPermissions(@PathVariable UUID folderId) {
    return aclService.getPermissions(folderId);
  }

  @PutMapping("/{folderId}/permissions")
  FolderPermissionsResponse updatePermissions(
      @PathVariable UUID folderId, @Valid @RequestBody FolderPermissionsRequest request) {
    return aclService.updatePermissions(folderId, request);
  }
}
