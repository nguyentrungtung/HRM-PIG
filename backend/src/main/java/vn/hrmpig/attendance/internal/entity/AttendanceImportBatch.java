package vn.hrmpig.attendance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import vn.hrmpig.attendance.internal.dto.ImportFormat;

/** Audit summary of one timekeeper file import execution (US-21). */
@Entity
@Table(name = "att_import_batch")
public class AttendanceImportBatch {

  @Id
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @Column(name = "group_id", nullable = false)
  private UUID groupId;

  @Column(name = "company_id", nullable = false)
  private UUID companyId;

  @Column(name = "mapping_id")
  private UUID mappingId;

  @Column(name = "file_name", nullable = false)
  private String fileName;

  @Column(name = "total_rows", nullable = false)
  private int totalRows;

  @Column(name = "inserted_count", nullable = false)
  private int insertedCount;

  @Column(name = "skipped_duplicates", nullable = false)
  private int skippedDuplicates;

  @Column(name = "error_count", nullable = false)
  private int errorCount;

  @Enumerated(EnumType.STRING)
  @Column(name = "format", nullable = false, length = 20)
  private ImportFormat format = ImportFormat.COLUMNS;

  @Column(name = "period_from")
  private LocalDate periodFrom;

  @Column(name = "period_to")
  private LocalDate periodTo;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "created_by")
  private UUID createdBy;

  /** Required by JPA. */
  protected AttendanceImportBatch() {}

  /** Creates a batch summary record. */
  public AttendanceImportBatch(
      UUID groupId,
      UUID companyId,
      UUID mappingId,
      String fileName,
      BatchCounts counts,
      UUID createdBy) {
    this.groupId = groupId;
    this.companyId = companyId;
    this.mappingId = mappingId;
    this.fileName = fileName;
    this.totalRows = counts.totalRows();
    this.insertedCount = counts.insertedCount();
    this.skippedDuplicates = counts.skippedDuplicates();
    this.errorCount = counts.errorCount();
    this.createdAt = Instant.now();
    this.createdBy = createdBy;
  }

  /** Records the file format and, for a statement, the period it covers (TASK-036). */
  public void describe(ImportFormat fileFormat, LocalDate from, LocalDate to) {
    this.format = fileFormat;
    this.periodFrom = from;
    this.periodTo = to;
  }

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public ImportFormat getFormat() {
    return format;
  }

  public LocalDate getPeriodFrom() {
    return periodFrom;
  }

  public LocalDate getPeriodTo() {
    return periodTo;
  }

  public UUID getMappingId() {
    return mappingId;
  }

  public String getFileName() {
    return fileName;
  }

  public int getTotalRows() {
    return totalRows;
  }

  public int getInsertedCount() {
    return insertedCount;
  }

  public int getSkippedDuplicates() {
    return skippedDuplicates;
  }

  public int getErrorCount() {
    return errorCount;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  /** Row counts recorded for an import batch. */
  public record BatchCounts(
      int totalRows, int insertedCount, int skippedDuplicates, int errorCount) {}
}
