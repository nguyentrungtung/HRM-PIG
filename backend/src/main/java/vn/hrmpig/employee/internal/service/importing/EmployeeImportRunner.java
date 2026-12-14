package vn.hrmpig.employee.internal.service.importing;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.dto.EmployeeRequest;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.EmployeeImportJob;
import vn.hrmpig.employee.internal.repository.EmployeeImportJobRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.employee.internal.service.EmployeeErrorCode;
import vn.hrmpig.employee.internal.service.EmployeeGuard;
import vn.hrmpig.employee.internal.service.EmployeeService;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.crypto.BlindIndex;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Runs one import in the background as the uploader (US-06, NFR-06): checks every row first, then
 * creates all records in one transaction through {@link EmployeeService#create} (BR-08:
 * all-or-nothing, same rules as the form).
 */
@Component
class EmployeeImportRunner {

  private static final Logger LOG = LoggerFactory.getLogger(EmployeeImportRunner.class);
  private static final int PROGRESS_EVERY = 100;
  private static final int LOOKUP_CHUNK = 1000;
  private static final Map<String, ImportColumn> CODE_COLUMNS =
      Map.of(
          EmployeeErrorCode.NATIONAL_ID_EXISTS.code(), ImportColumn.NATIONAL_ID,
          EmployeeErrorCode.EMAIL_EXISTS.code(), ImportColumn.EMAIL,
          EmployeeErrorCode.ACCOUNT_LINKED.code(), ImportColumn.EMAIL,
          EmployeeErrorCode.ATTENDANCE_CODE_EXISTS.code(), ImportColumn.ATTENDANCE_CODE,
          EmployeeErrorCode.INVALID_MANAGER.code(), ImportColumn.MANAGER_CODE,
          EmployeeErrorCode.INVALID_UNIT.code(), ImportColumn.UNIT_CODE);

  private final EmployeeImportJobRepository jobs;
  private final EmployeeRepository employees;
  private final EmployeeService service;
  private final EmployeeGuard guard;
  private final OrganizationFacade organization;
  private final BlindIndex blindIndex;
  private final CurrentTenant tenant;
  private final EntityManager entityManager;
  private final JsonMapper json;
  private final TransactionTemplate transaction;
  private final TransactionTemplate ownTransaction;
  private final Clock clock;

  /** A row that passed the cell checks. */
  private record Candidate(int row, EmployeeRequest request) {}

  /** A row refused while writing; rolls the whole import back. */
  private static final class RowRefused extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final transient ImportCellError error;

    RowRefused(ImportCellError error, Throwable cause) {
      super(error.message(), cause);
      this.error = error;
    }
  }

  @SuppressWarnings("PMD.ExcessiveParameterList")
  EmployeeImportRunner(
      EmployeeImportJobRepository jobs,
      EmployeeRepository employees,
      EmployeeService service,
      EmployeeGuard guard,
      OrganizationFacade organization,
      BlindIndex blindIndex,
      CurrentTenant tenant,
      EntityManager entityManager,
      JsonMapper json,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.jobs = jobs;
    this.employees = employees;
    this.service = service;
    this.guard = guard;
    this.organization = organization;
    this.blindIndex = blindIndex;
    this.tenant = tenant;
    this.entityManager = entityManager;
    this.json = json;
    this.transaction = new TransactionTemplate(transactionManager);
    // progress and group-wide lookups: own connection, visible while the import still runs
    this.ownTransaction = new TransactionTemplate(transactionManager);
    this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.clock = clock;
  }

  /**
   * Runs import {@code jobId} as the uploader whose {@code context} is given.
   *
   * @param jobId the queued import
   * @param companyId company the rows go to
   * @param rows parsed data rows
   * @param context security context of the uploader (rights and RLS are read from it)
   */
  @Async
  public void run(UUID jobId, UUID companyId, List<ImportRow> rows, SecurityContext context) {
    SecurityContextHolder.setContext(context);
    try {
      update(jobId, EmployeeImportJob::start);
      List<ImportCellError> errors = new ArrayList<>();
      List<Candidate> candidates = check(jobId, companyId, rows, errors);
      if (!errors.isEmpty()) {
        fail(jobId, errors);
        return;
      }
      int created = create(jobId, candidates);
      update(jobId, job -> job.succeed(created, clock.instant()));
    } catch (RowRefused e) {
      fail(jobId, List.of(e.error));
    } catch (RuntimeException e) {
      LOG.error("Employee import failed jobId={}", jobId, e);
      fail(jobId, List.of(new ImportCellError(0, "", "Lỗi hệ thống, hãy thử tải lại file")));
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  private List<Candidate> check(
      UUID jobId, UUID companyId, List<ImportRow> rows, List<ImportCellError> out) {
    EmployeeRowMapper mapper =
        transaction.execute(status ->
            new EmployeeRowMapper(
                companyId,
                organization.unitIdsByCode(companyId),
                employees
                    .findByCompanyIdAndStatusOrderByCodeAsc(companyId, EmployeeStatus.ACTIVE)
                    .stream()
                    .collect(
                        Collectors.toMap(
                            e -> e.getCode().toLowerCase(Locale.ROOT),
                            Employee::getId,
                            (a, b) -> a))));
    CallerAccess caller = guard.caller();
    Map<String, Integer> nationalIds = new HashMap<>();
    Map<String, Integer> emails = new HashMap<>();
    Map<String, Integer> attendanceCodes = new HashMap<>();
    List<Candidate> candidates = new ArrayList<>();
    int checked = 0;
    for (ImportRow row : rows) {
      checked++;
      if (checked % PROGRESS_EVERY == 0) {
        int processed = checked / 2; // checking is the first half of the bar
        update(jobId, job -> job.progress(processed));
      }
      EmployeeRowMapper.Result result = mapper.map(row);
      out.addAll(result.errors());
      EmployeeRequest request = result.request();
      if (request == null) {
        continue;
      }
      List<ImportCellError> rowErrors = new ArrayList<>();
      if (!caller.reaches(companyId, request.unitId(), null)) {
        rowErrors.add(error(row, ImportColumn.UNIT_CODE, "Đơn vị ngoài phạm vi dữ liệu của bạn"));
      }
      duplicate(row, ImportColumn.NATIONAL_ID, request.nationalId(), nationalIds, rowErrors);
      duplicate(row, ImportColumn.EMAIL, request.email(), emails, rowErrors);
      duplicate(
          row, ImportColumn.ATTENDANCE_CODE, request.attendanceCode(), attendanceCodes, rowErrors);
      out.addAll(rowErrors);
      if (rowErrors.isEmpty()) {
        candidates.add(new Candidate(row.rowNumber(), request));
      }
    }
    checkAgainstStoredRecords(companyId, candidates, out);
    out.sort(Comparator.comparingInt(ImportCellError::row).thenComparing(ImportCellError::column));
    return candidates;
  }

  /** BR-04 against records already stored: national id and e-mail group-wide, codes per company. */
  private void checkAgainstStoredRecords(
      UUID companyId, List<Candidate> candidates, List<ImportCellError> out) {
    Map<String, Candidate> byHash = new HashMap<>();
    Map<String, Candidate> byEmail = new HashMap<>();
    Map<String, Candidate> byCode = new HashMap<>();
    for (Candidate c : candidates) {
      byHash.put(blindIndex.of(c.request().nationalId()), c);
      byEmail.put(c.request().email().toLowerCase(Locale.ROOT), c);
      if (c.request().attendanceCode() != null) {
        byCode.put(c.request().attendanceCode().toLowerCase(Locale.ROOT), c);
      }
    }
    Set<String> takenHashes = new HashSet<>();
    Set<String> takenEmails = new HashSet<>();
    tenant.runAs(
        TenantContext.wholeGroup(organization.groupId()),
        () ->
            ownTransaction.executeWithoutResult(status -> {
              takenHashes.addAll(chunked(byHash.keySet(), employees::findTakenNationalIdHashes));
              takenEmails.addAll(chunked(byEmail.keySet(), employees::findTakenEmails));
            }));
    Set<String> takenCodes =
        new HashSet<>(
            transaction.execute(status ->
                chunked(
                    byCode.keySet(),
                    codes -> employees.findTakenAttendanceCodes(companyId, codes))));
    takenHashes.forEach(h ->
        out.add(
            new ImportCellError(
                byHash.get(h).row(),
                ImportColumn.NATIONAL_ID.title(),
                "Đã có nhân viên đang làm việc với CCCD này")));
    takenEmails.forEach(e ->
        out.add(
            new ImportCellError(
                byEmail.get(e).row(), ImportColumn.EMAIL.title(), "Email đã được dùng")));
    takenCodes.forEach(c ->
        out.add(
            new ImportCellError(
                byCode.get(c).row(),
                ImportColumn.ATTENDANCE_CODE.title(),
                "Mã chấm công đã được dùng trong công ty")));
  }

  private int create(UUID jobId, List<Candidate> candidates) {
    return transaction.execute(status -> {
      int done = 0;
      for (Candidate c : candidates) {
        try {
          service.createImported(c.request());
        } catch (BusinessException e) {
          ImportColumn column = CODE_COLUMNS.get(e.getErrorCode().code());
          throw new RowRefused(
              new ImportCellError(c.row(), column == null ? "" : column.title(), e.getMessage()),
              e);
        }
        done++;
        if (done % PROGRESS_EVERY == 0) {
          // flush first: pending audit and event-publication inserts must not be discarded
          entityManager.flush();
          entityManager.clear(); // keeps flushes cheap: no growing persistence context
          int processed = (candidates.size() + done) / 2;
          update(jobId, job -> job.progress(processed));
        }
      }
      return done;
    });
  }

  private static <T> List<String> chunked(
      Collection<String> values, Function<Collection<String>, List<T>> query) {
    List<String> all = new ArrayList<>(values);
    List<String> found = new ArrayList<>();
    for (int i = 0; i < all.size(); i += LOOKUP_CHUNK) {
      query.apply(all.subList(i, Math.min(i + LOOKUP_CHUNK, all.size()))).stream()
          .map(String::valueOf)
          .forEach(found::add);
    }
    return found;
  }

  private static void duplicate(
      ImportRow row,
      ImportColumn column,
      String value,
      Map<String, Integer> seen,
      List<ImportCellError> errors) {
    if (value == null) {
      return;
    }
    Integer first = seen.putIfAbsent(value.toLowerCase(Locale.ROOT), row.rowNumber());
    if (first != null) {
      errors.add(error(row, column, "Trùng với dòng " + first));
    }
  }

  private static ImportCellError error(ImportRow row, ImportColumn column, String message) {
    return new ImportCellError(row.rowNumber(), column.title(), message);
  }

  private void fail(UUID jobId, List<ImportCellError> errors) {
    String body = json.writeValueAsString(errors);
    update(jobId, job -> job.fail(body, clock.instant()));
  }

  private void update(UUID jobId, java.util.function.Consumer<EmployeeImportJob> change) {
    ownTransaction.executeWithoutResult(status ->
        jobs.findById(jobId)
            .ifPresent(job -> {
              change.accept(job);
              jobs.save(job);
            }));
  }
}
