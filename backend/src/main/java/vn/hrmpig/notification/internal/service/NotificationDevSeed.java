package vn.hrmpig.notification.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.notification.internal.entity.Announcement;
import vn.hrmpig.notification.internal.entity.AnnouncementTargetType;
import vn.hrmpig.notification.internal.entity.Notification;
import vn.hrmpig.notification.internal.entity.NotificationKind;
import vn.hrmpig.notification.internal.repository.AnnouncementRepository;
import vn.hrmpig.notification.internal.repository.NotificationRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;
import vn.hrmpig.shared.text.HtmlSanitizer;

/**
 * Demo internal announcements and in-app notifications per company (TASK-082): seeds one
 * company-wide announcement authored by HR and one unit-scoped announcement authored by the demo
 * manager, with mixed read/unread states and pre-marked {@code emailSentAt} so dev startup never
 * triggers outbox emails.
 */
@Component
@DevSeedOnly
class NotificationDevSeed implements DevSeedStep {

  private static final int ORDER = 90;
  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final int TITLE_MAX = 200;
  private static final int BODY_MAX = 500;
  private static final String HR_PREFIX = "hr";

  private static final String COMPANY_TITLE =
      "Thông báo quy định chấm công và nghỉ phép quý hiện tại";
  private static final String COMPANY_HTML =
      "<p>Kính gửi toàn thể anh/chị nhân viên,</p>"
          + "<p>Phòng Nhân sự thông báo lịch <strong>chấm công</strong> và <strong>đăng ký"
          + " nghỉ phép</strong> định kỳ trên hệ thống HRM:</p>"
          + "<ul>"
          + "<li>Thực hiện chấm công đầy đủ trước 08:00 và sau 17:00 hằng ngày.</li>"
          + "<li>Gửi đơn nghỉ phép, công tác trước ít nhất 01 ngày làm việc để quản lý duyệt"
          + " kịp thời.</li>"
          + "<li>Kiểm tra bảng công nháp vào đầu tháng kế tiếp trước khi phòng Nhân sự chốt"
          + " kỳ.</li>"
          + "</ul>";

  private static final String UNIT_TITLE = "Lịch họp giao ban tuần và rà soát công việc đơn vị";
  private static final String UNIT_HTML =
      "<p>Chào các thành viên trong đơn vị,</p>"
          + "<p>Đề nghị anh/chị chuẩn bị <strong>báo cáo tiến độ tuần</strong> và cập nhật các"
          + " đầu việc tồn đọng trước buổi giao ban sáng thứ Hai.</p>"
          + "<ul>"
          + "<li>Rà soát lịch trực và phân công hỗ trợ trong tuần.</li>"
          + "<li>Đề xuất các vướng mắc cần phối hợp liên phòng ban.</li>"
          + "</ul>";

  private final AnnouncementRepository announcements;
  private final NotificationRepository notifications;
  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final Clock clock;

  NotificationDevSeed(
      AnnouncementRepository announcements,
      NotificationRepository notifications,
      OrganizationFacade organization,
      EmployeeFacade employees,
      Clock clock) {
    this.announcements = announcements;
    this.notifications = notifications;
    this.organization = organization;
    this.employees = employees;
    this.clock = clock;
  }

  @Override
  public int order() {
    return ORDER;
  }

  @Override
  public void seed(DevSeedContext context) {
    UUID groupId = organization.groupId();
    Instant now = clock.instant();
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    for (String company : context.companyCodes()) {
      seedCompany(context, groupId, company, now, today);
    }
  }

  private void seedCompany(
      DevSeedContext context, UUID groupId, String company, Instant now, LocalDate today) {
    UUID companyId = context.company(company);
    if (!announcements
        .findByCompanyIdOrderByPublishedAtDesc(companyId, PageRequest.of(0, 1))
        .isEmpty()) {
      return;
    }
    EmployeeProfile hr = profileOf(context, company, HR_PREFIX);
    EmployeeProfile manager = profileOf(context, company, DevSeedContext.MANAGER_PREFIX);
    if (hr == null || hr.accountId() == null || manager == null || manager.accountId() == null) {
      return;
    }

    List<EmployeeSummary> active = employees.activeEmployees(companyId);
    Set<UUID> companyRecipients = resolveRecipients(active, null, today);
    if (!companyRecipients.isEmpty()) {
      Instant publishedAt = now.minus(Duration.ofDays(2));
      Instant readAt = now.minus(Duration.ofDays(1));
      publish(
          groupId,
          companyId,
          new SeedAnnouncement(
              COMPANY_TITLE,
              COMPANY_HTML,
              new Audience(AnnouncementTargetType.COMPANY, null, null, companyRecipients),
              hr,
              publishedAt,
              Set.of(hr.accountId(), manager.accountId()),
              readAt));
    }

    UUID managedUnitId = context.managedUnit(company);
    Set<UUID> unitSubtree = organization.unitSubtree(managedUnitId);
    Set<UUID> unitRecipients = resolveRecipients(active, unitSubtree, today);
    if (!unitRecipients.isEmpty()) {
      String unitName = organization.unitNames(List.of(managedUnitId)).get(managedUnitId);
      Instant publishedAt = now.minus(Duration.ofDays(1));
      publish(
          groupId,
          companyId,
          new SeedAnnouncement(
              UNIT_TITLE,
              UNIT_HTML,
              new Audience(AnnouncementTargetType.UNIT, managedUnitId, unitName, unitRecipients),
              manager,
              publishedAt,
              Set.of(manager.accountId()),
              publishedAt));
    }
  }

  private void publish(UUID groupId, UUID companyId, SeedAnnouncement spec) {
    String cleanContent = HtmlSanitizer.clean(spec.rawHtml());
    if (cleanContent == null) {
      return;
    }
    Audience audience = spec.audience();
    Announcement saved =
        announcements.saveAndFlush(
            new Announcement(
                groupId,
                companyId,
                new Announcement.Details(
                    spec.title().strip(),
                    cleanContent,
                    audience.targetType(),
                    audience.unitId(),
                    audience.unitName(),
                    spec.author().accountId(),
                    spec.author().fullName(),
                    spec.publishedAt(),
                    audience.recipients().size(),
                    List.of())));

    Notification.Details details =
        new Notification.Details(
            NotificationKind.ANNOUNCEMENT,
            NotificationService.truncate(saved.getTitle(), TITLE_MAX),
            NotificationService.truncate(plainText(cleanContent), BODY_MAX),
            "/announcements/" + saved.getId(),
            null,
            saved.getId());

    List<Notification> batch = new ArrayList<>(audience.recipients().size());
    for (UUID recipientId : audience.recipients()) {
      Notification row = new Notification(groupId, companyId, recipientId, details);
      row.markEmailSent(spec.publishedAt());
      if (spec.readBy().contains(recipientId)) {
        row.markRead(spec.readAt());
      }
      batch.add(row);
    }
    notifications.saveAll(batch);
  }

  private EmployeeProfile profileOf(DevSeedContext context, String company, String prefix) {
    return employees.profile(context.accountHolder(company, prefix)).orElse(null);
  }

  private static Set<UUID> resolveRecipients(
      List<EmployeeSummary> active, Set<UUID> unitSubtree, LocalDate today) {
    Set<UUID> result = new LinkedHashSet<>();
    for (EmployeeSummary employee : active) {
      if (!isActiveRecipient(employee, today)) {
        continue;
      }
      if (unitSubtree == null || unitSubtree.contains(employee.unitId())) {
        result.add(employee.accountId());
      }
    }
    return result;
  }

  private static boolean isActiveRecipient(EmployeeSummary employee, LocalDate today) {
    return employee.accountId() != null
        && employee.working()
        && (employee.leavingOn() == null || !employee.leavingOn().isBefore(today));
  }

  private static String plainText(String html) {
    return html.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
  }

  private record Audience(
      AnnouncementTargetType targetType, UUID unitId, String unitName, Set<UUID> recipients) {}

  private record SeedAnnouncement(
      String title,
      String rawHtml,
      Audience audience,
      EmployeeProfile author,
      Instant publishedAt,
      Set<UUID> readBy,
      Instant readAt) {}
}
