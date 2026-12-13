package vn.hrmpig.employee.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** One upload of the employee import template, processed in the background (US-06, NFR-06). */
@Entity
@Table(name = "emp_import_job")
public class EmployeeImportJob extends CompanyScopedEntity {

  /** Where the import is. */
  public enum Status {
    /** Accepted, not started. */
    QUEUED,
    /** Checking or writing rows. */
    RUNNING,
    /** Every row was created. */
    SUCCEEDED,
    /** Nothing was created; {@code errors} says why. */
    FAILED
  }

  @Column(name = "file_name", nullable = false, updatable = false)
  private String fileName;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false)
  private Status status;

  @Column(name = "total_rows", nullable = false, updatable = false)
  private int totalRows;

  @Column(name = "processed_rows", nullable = false)
  private int processedRows;

  @Column(name = "created_count", nullable = false)
  private int createdCount;

  @Column(name = "errors")
  private String errors;

  @Column(name = "finished_at")
  private Instant finishedAt;

  /** For JPA only. */
  protected EmployeeImportJob() {}

  /** A queued import of {@code totalRows} rows. */
  public EmployeeImportJob(UUID groupId, UUID companyId, String fileName, int totalRows) {
    super(groupId, companyId);
    this.fileName = fileName;
    this.totalRows = totalRows;
    this.status = Status.QUEUED;
  }

  /** Checking has started. */
  public void start() {
    this.status = Status.RUNNING;
  }

  /** Rows handled so far. */
  public void progress(int processed) {
    if (isFinished()) {
      return;
    }
    this.processedRows = processed;
  }

  /** Every row was created. */
  public void succeed(int created, Instant at) {
    if (isFinished()) {
      return;
    }
    this.status = Status.SUCCEEDED;
    this.processedRows = totalRows;
    this.createdCount = created;
    this.finishedAt = at;
  }

  /** Nothing was created; {@code errorsJson} is the JSON list of invalid cells. */
  public void fail(String errorsJson, Instant at) {
    if (isFinished()) {
      return;
    }
    this.status = Status.FAILED;
    this.processedRows = totalRows;
    this.createdCount = 0;
    this.errors = errorsJson;
    this.finishedAt = at;
  }

  /** Succeeded or failed: its outcome never changes again. */
  public boolean isFinished() {
    return status == Status.SUCCEEDED || status == Status.FAILED;
  }

  public String getFileName() {
    return fileName;
  }

  public Status getStatus() {
    return status;
  }

  public int getTotalRows() {
    return totalRows;
  }

  public int getProcessedRows() {
    return processedRows;
  }

  public int getCreatedCount() {
    return createdCount;
  }

  public String getErrors() {
    return errors;
  }

  public Instant getFinishedAt() {
    return finishedAt;
  }
}
