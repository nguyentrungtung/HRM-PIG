package vn.hrmpig.employee.internal.service.contract;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.employee.ContractExpiring;
import vn.hrmpig.employee.internal.dto.ExpiringContractResponse;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.EmploymentContract;
import vn.hrmpig.employee.internal.repository.ContractRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.employee.internal.service.EmployeeGuard;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Contracts ending soon (US-07): the HR list filtered 30/60/90 days, and the daily scan that
 * reminds company HR once per contract end date by e-mail and with {@link ContractExpiring} (BR-06,
 * BR-19).
 */
@Service
public class ContractExpiryService {

  private static final Logger LOG = LoggerFactory.getLogger(ContractExpiryService.class);
  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final int MAX_DAYS = 365;

  private final ContractRepository contracts;
  private final EmployeeRepository employees;
  private final EmployeeGuard guard;
  private final IdentityFacade identity;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final ApplicationEventPublisher events;
  private final ObjectProvider<JavaMailSender> mailSender;
  private final TransactionTemplate ownTransaction;
  private final Clock clock;

  private record Reminder(ContractExpiring event, List<String> to) {}

  @SuppressWarnings("PMD.ExcessiveParameterList")
  ContractExpiryService(
      ContractRepository contracts,
      EmployeeRepository employees,
      EmployeeGuard guard,
      IdentityFacade identity,
      OrganizationFacade organization,
      CurrentTenant tenant,
      ApplicationEventPublisher events,
      ObjectProvider<JavaMailSender> mailSender,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.contracts = contracts;
    this.employees = employees;
    this.guard = guard;
    this.identity = identity;
    this.organization = organization;
    this.tenant = tenant;
    this.events = events;
    this.mailSender = mailSender;
    // own transaction: the group-wide tenant context applies when the connection is taken
    this.ownTransaction = new TransactionTemplate(transactionManager);
    this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.clock = clock;
  }

  /**
   * Running contracts of {@code companyId} ending within {@code days} (1–365), limited to the
   * employees in the caller's data scope.
   */
  @Transactional(readOnly = true)
  public List<ExpiringContractResponse> listExpiring(UUID companyId, int days) {
    CallerAccess caller = guard.caller();
    if (!caller.can(companyId, Feature.EMPLOYEES, Action.VIEW)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing EMPLOYEES:VIEW");
    }
    int window = Math.clamp(days, 1, MAX_DAYS);
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    Map<UUID, Optional<Employee>> people = new HashMap<>();
    List<ExpiringContractResponse> result = new ArrayList<>();
    for (EmploymentContract c :
        contracts.findEndingBetween(companyId, today, today.plusDays(window))) {
      Optional<Employee> employee =
          people
              .computeIfAbsent(c.getEmployeeId(), employees::findById)
              .filter(e -> caller.reaches(e.getCompanyId(), e.getUnitId(), e.getAccountId()));
      employee.ifPresent(e ->
          result.add(
              new ExpiringContractResponse(
                  c.getId(),
                  e.getId(),
                  e.getCode(),
                  e.getFullName(),
                  c.getNumber(),
                  c.getType(),
                  c.getEndDate(),
                  ChronoUnit.DAYS.between(today, c.getEndDate()))));
    }
    return result;
  }

  /** Daily scan (default 08:00 Vietnam time) under ShedLock. */
  @Scheduled(cron = "${app.employee.contract-expiry-cron:0 0 8 * * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(
      name = "employee:contract-expiry-scan",
      lockAtMostFor = "PT10M",
      lockAtLeastFor = "PT10S")
  public void scheduledScan() {
    scanExpiringContracts(LocalDate.now(clock.withZone(VN_ZONE)));
  }

  /**
   * Reminds HR of every running contract that ends within 30 days of {@code today} and was not
   * reminded for its current end date; e-mails go out after the marks are committed.
   *
   * @param today the scan day
   * @return number of reminders
   */
  public int scanExpiringContracts(LocalDate today) {
    List<Reminder> reminders =
        tenant.callAs(
            TenantContext.wholeGroup(organization.groupId()),
            () -> ownTransaction.execute(status -> mark(today)));
    reminders.forEach(this::email);
    return reminders.size();
  }

  private List<Reminder> mark(LocalDate today) {
    Map<UUID, List<String>> hr = new HashMap<>();
    List<Reminder> reminders = new ArrayList<>();
    for (EmploymentContract c :
        contracts.findEndingBetween(today, today.plusDays(ContractRules.NOTICE_DAYS))) {
      if (c.getExpiryNotifiedAt() != null) {
        continue;
      }
      Optional<Employee> employee = employees.findById(c.getEmployeeId());
      ContractExpiring event =
          new ContractExpiring(
              c.getId(),
              c.getGroupId(),
              c.getCompanyId(),
              c.getEmployeeId(),
              employee.map(Employee::getCode).orElse(""),
              employee.map(Employee::getFullName).orElse(""),
              c.getNumber(),
              c.getEndDate(),
              ChronoUnit.DAYS.between(today, c.getEndDate()));
      events.publishEvent(event);
      c.markExpiryNotified(clock.instant());
      reminders.add(
          new Reminder(
              event, hr.computeIfAbsent(c.getCompanyId(), identity::companyEmployeeHrEmails)));
    }
    return reminders;
  }

  private void email(Reminder reminder) {
    JavaMailSender sender = mailSender.getIfAvailable();
    if (sender == null || reminder.to().isEmpty()) {
      return;
    }
    ContractExpiring e = reminder.event();
    try {
      SimpleMailMessage message = new SimpleMailMessage();
      message.setTo(reminder.to().toArray(String[]::new));
      message.setSubject("Hợp đồng sắp hết hạn: " + e.employeeCode() + " " + e.employeeName());
      message.setText(
          "Hợp đồng số "
              + e.number()
              + " của "
              + e.employeeName()
              + " ("
              + e.employeeCode()
              + ") hết hạn ngày "
              + e.endDate()
              + " (còn "
              + e.daysRemaining()
              + " ngày).");
      sender.send(message);
    } catch (RuntimeException ex) {
      LOG.warn("Contract expiry e-mail failed contractId={}", e.contractId(), ex);
    }
  }
}
