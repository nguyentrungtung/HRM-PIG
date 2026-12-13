package vn.hrmpig.attendance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Reusable column-mapping template for importing timekeeper files (US-21). */
@Entity
@Table(name = "att_import_mapping")
public class AttendanceImportMapping extends CompanyScopedEntity {

  @Column(name = "name", nullable = false)
  private String name;

  @Column(name = "attendance_code_column", nullable = false)
  private String attendanceCodeColumn;

  @Column(name = "time_mode", nullable = false)
  private String timeMode;

  @Column(name = "datetime_column")
  private String datetimeColumn;

  @Column(name = "datetime_format")
  private String datetimeFormat;

  @Column(name = "date_column")
  private String dateColumn;

  @Column(name = "time_column")
  private String timeColumn;

  @Column(name = "date_format")
  private String dateFormat;

  @Column(name = "time_format")
  private String timeFormat;

  @Column(name = "header_row", nullable = false)
  private int headerRow = 1;

  /** Required by JPA. */
  protected AttendanceImportMapping() {}

  /** Creates a mapping template for {@code companyId}. */
  public AttendanceImportMapping(UUID groupId, UUID companyId, ImportMappingSpec spec) {
    super(groupId, companyId);
    apply(spec);
  }

  /** Replaces all mapping settings. */
  public void apply(ImportMappingSpec spec) {
    this.name = spec.name();
    this.attendanceCodeColumn = spec.attendanceCodeColumn();
    this.timeMode = spec.timeMode();
    this.datetimeColumn = spec.datetimeColumn();
    this.datetimeFormat = spec.datetimeFormat();
    this.dateColumn = spec.dateColumn();
    this.timeColumn = spec.timeColumn();
    this.dateFormat = spec.dateFormat();
    this.timeFormat = spec.timeFormat();
    this.headerRow = spec.headerRow();
  }

  public String getName() {
    return name;
  }

  public String getAttendanceCodeColumn() {
    return attendanceCodeColumn;
  }

  public String getTimeMode() {
    return timeMode;
  }

  public String getDatetimeColumn() {
    return datetimeColumn;
  }

  public String getDatetimeFormat() {
    return datetimeFormat;
  }

  public String getDateColumn() {
    return dateColumn;
  }

  public String getTimeColumn() {
    return timeColumn;
  }

  public String getDateFormat() {
    return dateFormat;
  }

  public String getTimeFormat() {
    return timeFormat;
  }

  public int getHeaderRow() {
    return headerRow;
  }

  /** Value object carrying validated mapping fields. */
  public record ImportMappingSpec(
      String name,
      String attendanceCodeColumn,
      String timeMode,
      String datetimeColumn,
      String datetimeFormat,
      String dateColumn,
      String timeColumn,
      String dateFormat,
      String timeFormat,
      int headerRow) {}
}
