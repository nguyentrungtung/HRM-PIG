package vn.hrmpig.document.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.document.DocumentExpiring;
import vn.hrmpig.document.EmployeeScopeLookup;
import vn.hrmpig.document.internal.dto.ExpiringDocumentResponse;
import vn.hrmpig.document.internal.entity.DocumentFile;
import vn.hrmpig.document.internal.entity.DocumentType;
import vn.hrmpig.document.internal.repository.DocumentFileRepository;
import vn.hrmpig.document.internal.repository.DocumentTypeRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/** Queries expiring documents (30/60/90 days) and runs daily HR reminders (US-25, BR-19). */
@Service
public class DocumentExpiryService {

  private static final Logger LOG = LoggerFactory.getLogger(DocumentExpiryService.class);
  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final DocumentFileRepository files;
  private final DocumentTypeRepository types;
  private final EmployeeScopeLookup employees;
  private final IdentityFacade identity;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final CurrentAccess access;
  private final DocumentProperties properties;
  private final ApplicationEventPublisher events;
  private final ObjectProvider<JavaMailSender> mailSender;
  private final TransactionTemplate tx;
  private final Clock clock;

  private record PendingEmail(DocumentFile doc, String typeName, long remaining, List<String> to) {}

  @SuppressWarnings("PMD.ExcessiveParameterList")
  DocumentExpiryService(
      DocumentFileRepository files,
      DocumentTypeRepository types,
      EmployeeScopeLookup employees,
      IdentityFacade identity,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      CurrentAccess access,
      DocumentProperties properties,
      ApplicationEventPublisher events,
      ObjectProvider<JavaMailSender> mailSender,
      TransactionTemplate tx,
      Clock clock) {
    this.files = files;
    this.types = types;
    this.employees = employees;
    this.identity = identity;
    this.orgs = orgs;
    this.tenant = tenant;
    this.access = access;
    this.properties = properties;
    this.events = events;
    this.mailSender = mailSender;
    this.tx = tx;
    this.clock = clock;
  }

  /** Lists expiring documents of a company within {@code withinDays} (default 30/60/90). */
  @Transactional(readOnly = true)
  public List<ExpiringDocumentResponse> listExpiring(UUID companyId, int withinDays) {
    CallerAccess caller =
        access.get().orElseThrow(() -> new AccessDeniedException("Authentication required"));
    if (!caller.can(companyId, Feature.DOCUMENTS, Action.VIEW)) {
      throw new AccessDeniedException("Missing DOCUMENTS:VIEW");
    }
    int days = withinDays <= 0 ? properties.expiryNoticeDays() : Math.min(withinDays, 365);
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    LocalDate until = today.plusDays(days);
    boolean canSensitive = caller.canViewSensitive(companyId);
    Map<UUID, DocumentType> typeMap =
        types.findByCompanyIdOrderByNameAsc(companyId).stream()
            .collect(Collectors.toMap(DocumentType::getId, Function.identity()));
    Map<UUID, EmployeeScopeLookup.EmployeeScope> activeEmployees =
        employees.findActiveByCompany(companyId);

    return files
        .findByCompanyIdAndExpiresAtBetweenOrderByExpiresAtAsc(companyId, today, until)
        .stream()
        .map(row ->
            toExpiringResponse(
                row,
                caller,
                typeMap.get(row.getDocTypeId()),
                activeEmployees.get(row.getEmployeeId()),
                canSensitive,
                today))
        .filter(item -> item != null)
        .toList();
  }

  /** Scheduled daily scan (08:00 Vietnam time) under ShedLock for expiring documents. */
  @Scheduled(cron = "${app.document.expiry-scan-cron:0 0 8 * * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = "document:expiry-scan", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
  public void scheduledScan() {
    scanExpiringDocuments(LocalDate.now(clock.withZone(VN_ZONE)));
  }

  /**
   * Scans documents expiring within {@code expiryNoticeDays} of {@code today} (ignoring documents
   * without {@code expiresAt}), publishes {@link DocumentExpiring}, and notifies company HR once.
   */
  public int scanExpiringDocuments(LocalDate today) {
    UUID groupId = orgs.groupId();
    List<PendingEmail> emails =
        tenant.callAs(TenantContext.wholeGroup(groupId), () -> runScanInTx(today));
    for (PendingEmail item : emails) {
      sendHrReminderEmail(item);
    }
    return emails.size();
  }

  private List<PendingEmail> runScanInTx(LocalDate today) {
    return tx.execute(status -> {
      int noticeDays = properties.expiryNoticeDays();
      LocalDate until = today.plusDays(noticeDays);
      List<DocumentFile> candidates = files.findByExpiresAtBetweenOrderByExpiresAtAsc(today, until);
      Instant now = Instant.now(clock);
      Instant cooldownCutoff = now.minus(noticeDays, ChronoUnit.DAYS);
      Map<UUID, DocumentType> typeCache = new HashMap<>();
      Map<UUID, List<String>> hrCache = new HashMap<>();
      List<PendingEmail> pending = new ArrayList<>();

      for (DocumentFile doc : candidates) {
        if (doc.getExpiryNotifiedAt() != null
            && doc.getExpiryNotifiedAt().isAfter(cooldownCutoff)) {
          continue;
        }
        DocumentType type =
            typeCache.computeIfAbsent(doc.getDocTypeId(), id -> types.findById(id).orElse(null));
        String typeName = type == null ? "" : type.getName();
        long remaining = ChronoUnit.DAYS.between(today, doc.getExpiresAt());
        events.publishEvent(
            new DocumentExpiring(
                doc.getId(),
                doc.getGroupId(),
                doc.getCompanyId(),
                doc.getEmployeeId(),
                typeName,
                doc.getOriginalName(),
                doc.getExpiresAt(),
                remaining));
        List<String> recipients =
            hrCache.computeIfAbsent(doc.getCompanyId(), identity::companyDocumentHrEmails);
        doc.markExpiryNotified(now);
        pending.add(new PendingEmail(doc, typeName, remaining, recipients));
      }
      if (!pending.isEmpty()) {
        files.saveAll(pending.stream().map(PendingEmail::doc).toList());
      }
      return pending;
    });
  }

  private void sendHrReminderEmail(PendingEmail item) {
    JavaMailSender sender = mailSender.getIfAvailable();
    if (sender == null || item.to().isEmpty()) {
      return;
    }
    try {
      SimpleMailMessage msg = new SimpleMailMessage();
      msg.setTo(item.to().toArray(String[]::new));
      msg.setSubject("Nhắc giấy tờ sắp hết hạn: " + item.typeName());
      msg.setText(
          "Giấy tờ \""
              + item.doc().getOriginalName()
              + "\" ("
              + item.typeName()
              + ") sẽ hết hạn vào ngày "
              + item.doc().getExpiresAt()
              + " (còn "
              + item.remaining()
              + " ngày).");
      sender.send(msg);
    } catch (RuntimeException ex) {
      LOG.warn("Failed to send expiry reminder email for document {}", item.doc().getId(), ex);
    }
  }

  private ExpiringDocumentResponse toExpiringResponse(
      DocumentFile row,
      CallerAccess caller,
      DocumentType type,
      EmployeeScopeLookup.EmployeeScope cachedEmp,
      boolean canSensitive,
      LocalDate today) {
    EmployeeScopeLookup.EmployeeScope emp =
        cachedEmp != null ? cachedEmp : employees.find(row.getEmployeeId()).orElse(null);
    if (emp == null || !caller.reaches(emp.companyId(), emp.unitId(), emp.accountId())) {
      return null;
    }
    boolean sensitive = type != null && type.isSensitive();
    boolean canAccess = !sensitive || canSensitive;
    long remaining = ChronoUnit.DAYS.between(today, row.getExpiresAt());
    return new ExpiringDocumentResponse(
        row.getId(),
        row.getCompanyId(),
        row.getEmployeeId(),
        emp.code(),
        emp.fullName(),
        row.getDocTypeId(),
        type == null ? "" : type.getName(),
        sensitive,
        canAccess,
        canAccess ? row.getOriginalName() : "Đã ẩn (dữ liệu nhạy cảm)",
        row.getExpiresAt(),
        remaining,
        DocumentExpiryHelper.status(row.getExpiresAt(), today, properties.expiryNoticeDays()));
  }
}
