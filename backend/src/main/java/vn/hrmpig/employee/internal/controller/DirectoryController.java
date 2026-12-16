package vn.hrmpig.employee.internal.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.employee.internal.dto.DirectoryEntry;
import vn.hrmpig.employee.internal.dto.DirectoryFilter;
import vn.hrmpig.employee.internal.service.DirectoryService;
import vn.hrmpig.shared.PageResponse;

/** Group-wide internal employee directory (US-28, BR-25); contract in docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1/directory")
@PreAuthorize("isAuthenticated()")
class DirectoryController {

  private final DirectoryService directory;

  DirectoryController(DirectoryService directory) {
    this.directory = directory;
  }

  @GetMapping
  PageResponse<DirectoryEntry> search(
      @ModelAttribute DirectoryFilter filter,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return directory.search(filter, page, size);
  }
}
