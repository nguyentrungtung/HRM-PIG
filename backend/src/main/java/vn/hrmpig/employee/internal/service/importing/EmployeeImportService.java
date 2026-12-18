package vn.hrmpig.employee.internal.service.importing;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.employee.internal.entity.EmployeeImportJob;
import vn.hrmpig.employee.internal.repository.EmployeeImportJobRepository;
import vn.hrmpig.employee.internal.service.EmployeeErrorCode;
import vn.hrmpig.employee.internal.service.EmployeeGuard;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Accepts import files and answers their progress (US-06). The header is checked at once (AC3); the
 * rows are checked and written by {@link EmployeeImportRunner} after the job is committed.
 */
@Service
public class EmployeeImportService {

  /** Largest accepted import file. */
  static final long MAX_BYTES = 10L * 1024 * 1024;

  /** Finished imports (and their error reports) are kept this long. */
  static final Duration KEEP = Duration.ofDays(30);

  private static final int MAX_NAME = 255;

  private final EmployeeImportJobRepository jobs;
  private final EmployeeImportRunner runner;
  private final EmployeeGuard guard;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final JsonMapper json;
  private final TransactionTemplate ownTransaction;
  private final TransactionTemplate transaction;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  EmployeeImportService(
      EmployeeImportJobRepository jobs,
      EmployeeImportRunner runner,
      EmployeeGuard guard,
      OrganizationFacade organization,
      CurrentTenant tenant,
      JsonMapper json,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.jobs = jobs;
    this.runner = runner;
    this.guard = guard;
    this.organization = organization;
    this.tenant = tenant;
    this.json = json;
    this.ownTransaction = new TransactionTemplate(transactionManager);
    this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.transaction = new TransactionTemplate(transactionManager);
    this.clock = clock;
  }

  /**
   * Checks the file and queues its import into {@code companyId}. The file is parsed before any
   * transaction opens, so a slow parse holds no database connection.
   *
   * @return the queued import
   */
  public EmployeeImportJobResponse start(UUID companyId, MultipartFile file) {
    CallerAccess caller = guard.caller();
    if (!caller.can(companyId, Feature.EMPLOYEES, Action.CREATE)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing EMPLOYEES:CREATE");
    }
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "No such company");
    }
    if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) {
      throw new BusinessException(
          EmployeeErrorCode.IMPORT_FILE, "Upload a non-empty .xlsx file of at most 10 MB");
    }
    List<ImportRow> rows = read(file);
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(SecurityContextHolder.getContext().getAuthentication());
    return transaction.execute(status -> queue(companyId, name(file), rows, context));
  }

  private EmployeeImportJobResponse queue(
      UUID companyId, String fileName, List<ImportRow> rows, SecurityContext context) {
    EmployeeImportJob job =
        jobs.save(new EmployeeImportJob(organization.groupId(), companyId, fileName, rows.size()));
    UUID jobId = job.getId();
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            runner.run(jobId, companyId, rows, context);
          }
        });
    return toResponse(job);
  }

  /** An import the caller may see: their own, or any of a company where they may import. */
  @Transactional(readOnly = true)
  public EmployeeImportJobResponse get(UUID id) {
    return toResponse(visible(id));
  }

  /** Error report of an import as .xlsx. */
  @Transactional(readOnly = true)
  public byte[] errorReport(UUID id) {
    return ImportWorkbooks.errorReport(errors(visible(id)));
  }

  /** Imports cut off by a restart never finish: fail them so HR uploads again. */
  @EventListener(ApplicationReadyEvent.class)
  public void failInterrupted() {
    String body =
        json.writeValueAsString(
            List.of(
                new ImportCellError(
                    0, "", "Bị gián đoạn do máy chủ khởi động lại, hãy tải lại file")));
    tenant.runAs(
        TenantContext.wholeGroup(organization.groupId()),
        () ->
            ownTransaction.executeWithoutResult(status ->
                jobs.findByStatusIn(
                        List.of(EmployeeImportJob.Status.QUEUED, EmployeeImportJob.Status.RUNNING))
                    .forEach(job -> job.fail(body, clock.instant()))));
  }

  /**
   * Drops imports finished more than {@link #KEEP} ago, error reports included (under ShedLock).
   */
  @Scheduled(cron = "${app.employee.import-purge-cron:0 30 3 * * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = "employee:import-purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
  public void purgeOld() {
    tenant.runAs(
        TenantContext.wholeGroup(organization.groupId()),
        () ->
            ownTransaction.executeWithoutResult(
                status -> jobs.deleteFinishedBefore(clock.instant().minus(KEEP))));
  }

  private EmployeeImportJob visible(UUID id) {
    CallerAccess caller = guard.caller();
    return jobs.findById(id)
        .filter(job ->
            caller.accountId().equals(job.getCreatedBy())
                || caller.can(job.getCompanyId(), Feature.EMPLOYEES, Action.CREATE))
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such import"));
  }

  private static List<ImportRow> read(MultipartFile file) {
    try (InputStream in = file.getInputStream()) {
      return EmployeeSheetParser.parse(in);
    } catch (IOException e) {
      throw new BusinessException(EmployeeErrorCode.IMPORT_FILE, "Could not read the file");
    }
  }

  private static String name(MultipartFile file) {
    String name = file.getOriginalFilename();
    if (name == null || name.isBlank()) {
      return "upload.xlsx";
    }
    String plain = name.replaceAll("[\\\\/\\p{Cntrl}]", "_").strip();
    return plain.length() > MAX_NAME ? plain.substring(0, MAX_NAME) : plain;
  }

  private List<ImportCellError> errors(EmployeeImportJob job) {
    return job.getErrors() == null
        ? List.of()
        : Arrays.asList(json.readValue(job.getErrors(), ImportCellError[].class));
  }

  private EmployeeImportJobResponse toResponse(EmployeeImportJob job) {
    return new EmployeeImportJobResponse(
        job.getId(),
        job.getCompanyId(),
        job.getFileName(),
        job.getStatus(),
        job.getTotalRows(),
        job.getProcessedRows(),
        job.getCreatedCount(),
        errors(job),
        job.getCreatedAt(),
        job.getFinishedAt());
  }
}
