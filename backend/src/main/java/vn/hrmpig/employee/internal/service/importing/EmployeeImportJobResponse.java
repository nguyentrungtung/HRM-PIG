package vn.hrmpig.employee.internal.service.importing;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.employee.internal.entity.EmployeeImportJob;

/**
 * Progress and result of an import (US-06).
 *
 * @param id import id
 * @param companyId company the rows go to
 * @param fileName uploaded file name
 * @param status where it is
 * @param totalRows data rows in the file
 * @param processedRows rows written so far
 * @param createdCount records created (SUCCEEDED)
 * @param errors invalid cells (FAILED)
 * @param createdAt upload time
 * @param finishedAt end time, or null
 */
public record EmployeeImportJobResponse(
    UUID id,
    UUID companyId,
    String fileName,
    EmployeeImportJob.Status status,
    int totalRows,
    int processedRows,
    int createdCount,
    List<ImportCellError> errors,
    Instant createdAt,
    Instant finishedAt) {

  /** Copies the errors. */
  public EmployeeImportJobResponse {
    errors = List.copyOf(errors);
  }
}
