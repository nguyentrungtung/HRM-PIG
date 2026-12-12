package vn.hrmpig.attendance.internal.service.punch;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.attendance.AttendanceFacade;
import vn.hrmpig.attendance.internal.dto.AttendanceImportResultResponse;
import vn.hrmpig.attendance.internal.dto.ImportBatchSummaryResponse;
import vn.hrmpig.attendance.internal.dto.ImportRowErrorDto;
import vn.hrmpig.attendance.internal.entity.AttendanceImportBatch;
import vn.hrmpig.attendance.internal.entity.AttendanceImportBatch.BatchCounts;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping;
import vn.hrmpig.attendance.internal.repository.AttendanceImportBatchRepository;
import vn.hrmpig.attendance.internal.repository.AttendanceImportMappingRepository;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.AttendanceGuard;
import vn.hrmpig.attendance.internal.service.punch.TimekeeperFileParser.ParsedRow;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Imports timekeeper .xlsx/.csv punches in batches with duplicate skipping (US-21 AC1-AC3). */
@Service
public class AttendanceImportService {

  private static final long MAX_FILE_BYTES = 20L * 1024 * 1024;
  private static final int BATCH_SIZE = 500;
  private static final String INSERT_SQL =
      "insert into att_punch (id, group_id, company_id, employee_id, punched_at, work_date,"
          + " source, import_batch_id, created_at, created_by)"
          + " values (?, ?, ?, ?, ?, ?, 'FILE', ?, ?, ?)"
          + " on conflict (company_id, employee_id, punched_at) do nothing";

  private final AttendanceGuard guard;
  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final AttendanceFacade attendance;
  private final AttendanceImportMappingRepository mappings;
  private final AttendanceImportBatchRepository batches;
  private final JdbcTemplate jdbc;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AttendanceImportService(
      AttendanceGuard guard,
      OrganizationFacade organization,
      EmployeeFacade employees,
      AttendanceFacade attendance,
      AttendanceImportMappingRepository mappings,
      AttendanceImportBatchRepository batches,
      JdbcTemplate jdbc) {
    this.guard = guard;
    this.organization = organization;
    this.employees = employees;
    this.attendance = attendance;
    this.mappings = mappings;
    this.batches = batches;
    this.jdbc = jdbc;
  }

  /** Lists the 20 most recent import batches of {@code companyId}. */
  @Transactional(readOnly = true)
  public List<ImportBatchSummaryResponse> recentBatches(UUID companyId) {
    guard.checkView(companyId);
    return batches.findTop20ByCompanyIdOrderByCreatedAtDesc(companyId).stream()
        .map(
            b ->
                new ImportBatchSummaryResponse(
                    b.getId(),
                    b.getMappingId(),
                    b.getFileName(),
                    b.getTotalRows(),
                    b.getInsertedCount(),
                    b.getSkippedDuplicates(),
                    b.getErrorCount(),
                    b.getCreatedAt()))
        .toList();
  }

  /** Parses {@code file}, matches employees, inserts punches in batches, and records batch log. */
  @Transactional
  public AttendanceImportResultResponse importFile(
      UUID companyId, UUID mappingId, MultipartFile file) {
    guard.checkManage(companyId);
    AttendanceImportMapping mapping = validateAndLoadMapping(companyId, mappingId, file);
    String fileName = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
    List<ParsedRow> parsed = readRows(fileName, file, mapping);

    List<ImportRowErrorDto> errors = new ArrayList<>();
    List<PunchRow> validRows = matchRows(companyId, parsed, errors);

    UUID groupId = organization.groupId();
    UUID accountId = guard.caller().accountId();
    AttendanceImportBatch batch =
        batches.saveAndFlush(
            new AttendanceImportBatch(
                groupId,
                companyId,
                mappingId,
                fileName,
                new BatchCounts(parsed.size(), 0, 0, errors.size()),
                accountId));

    int inserted = insertInBatches(groupId, companyId, batch.getId(), accountId, validRows);
    int skippedDuplicates = validRows.size() - inserted;

    // Update final counts on the batch row
    jdbc.update(
        "update att_import_batch set inserted_count = ?, skipped_duplicates = ? where id = ?",
        inserted,
        skippedDuplicates,
        batch.getId());

    return new AttendanceImportResultResponse(
        batch.getId(),
        fileName,
        parsed.size(),
        inserted,
        skippedDuplicates,
        errors.size(),
        errors);
  }

  private AttendanceImportMapping validateAndLoadMapping(
      UUID companyId, UUID mappingId, MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_IMPORT_FILE, "Uploaded file is empty");
    }
    if (file.getSize() > MAX_FILE_BYTES) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_IMPORT_FILE, "File exceeds 20 MB limit");
    }
    AttendanceImportMapping mapping =
        mappings
            .findById(mappingId)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND));
    if (!mapping.getCompanyId().equals(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND);
    }
    return mapping;
  }

  private List<PunchRow> matchRows(
      UUID companyId, List<ParsedRow> parsed, List<ImportRowErrorDto> errors) {
    Map<String, UUID> codeMap = employees.attendanceCodeMap(companyId);
    List<PunchRow> validRows = new ArrayList<>();
    for (ParsedRow row : parsed) {
      if (row.error() != null) {
        errors.add(
            new ImportRowErrorDto(
                row.rowNumber(), row.attendanceCode(), row.rawTimestamp(), row.error()));
        continue;
      }
      UUID employeeId = codeMap.get(row.attendanceCode().toLowerCase(Locale.ROOT));
      if (employeeId == null) {
        errors.add(
            new ImportRowErrorDto(
                row.rowNumber(),
                row.attendanceCode(),
                row.rawTimestamp(),
                "Attendance code does not match any active employee"));
        continue;
      }
      Instant punchedAt =
          row.timestamp()
              .atZone(WebPunchService.DEFAULT_ZONE)
              .toInstant()
              .truncatedTo(ChronoUnit.SECONDS);
      LocalDate workDate =
          attendance
              .resolvePunchWorkDate(companyId, employeeId, row.timestamp())
              .orElse(row.timestamp().toLocalDate());
      validRows.add(new PunchRow(employeeId, punchedAt, workDate));
    }
    return validRows;
  }

  private List<ParsedRow> readRows(
      String fileName, MultipartFile file, AttendanceImportMapping mapping) {
    try (InputStream in = file.getInputStream()) {
      return TimekeeperFileParser.parse(fileName, in, mapping);
    } catch (IOException ex) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_IMPORT_FILE, "Could not read uploaded file");
    }
  }

  private int insertInBatches(
      UUID groupId, UUID companyId, UUID batchId, UUID accountId, List<PunchRow> rows) {
    int inserted = 0;
    Timestamp now = Timestamp.from(Instant.now());
    for (int i = 0; i < rows.size(); i += BATCH_SIZE) {
      List<PunchRow> chunk = rows.subList(i, Math.min(i + BATCH_SIZE, rows.size()));
      int[][] counts =
          jdbc.batchUpdate(
              INSERT_SQL,
              chunk,
              chunk.size(),
              (ps, row) -> {
                ps.setObject(1, UUID.randomUUID());
                ps.setObject(2, groupId);
                ps.setObject(3, companyId);
                ps.setObject(4, row.employeeId());
                ps.setTimestamp(5, Timestamp.from(row.punchedAt()));
                ps.setDate(6, Date.valueOf(row.workDate()));
                ps.setObject(7, batchId);
                ps.setTimestamp(8, now);
                ps.setObject(9, accountId);
              });
      for (int[] batchCounts : counts) {
        for (int c : batchCounts) {
          if (c > 0) {
            inserted += c;
          }
        }
      }
    }
    return inserted;
  }

  private record PunchRow(UUID employeeId, Instant punchedAt, LocalDate workDate) {}
}
