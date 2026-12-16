package vn.hrmpig.shared.internal.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.shared.excel.ExcelSheets;
import vn.hrmpig.shared.excel.RowError;

/**
 * Turns the {@code errors} of a refused import (422 {@code COMMON_IMPORT_ROWS_INVALID}) into the
 * downloadable error file (TASK-036 AC6). Stateless: the client sends back what it was given.
 */
@RestController
@RequestMapping("/api/v1")
class ImportErrorReportController {

  @PostMapping("/import-error-reports")
  ResponseEntity<byte[]> report(@Valid @RequestBody ErrorReportRequest request) {
    return ExcelSheets.download("bao-cao-loi-nhap.xlsx", ExcelSheets.errorReport(request.errors()));
  }

  /** The rows to list; at most one per cell of the largest accepted file. */
  record ErrorReportRequest(@NotNull @Size(max = 50_000) List<@NotNull @Valid RowError> errors) {}
}
