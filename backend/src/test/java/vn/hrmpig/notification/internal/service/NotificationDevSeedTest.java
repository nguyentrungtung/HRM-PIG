package vn.hrmpig.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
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
import vn.hrmpig.shared.text.HtmlSanitizer;

/** Unit tests for {@link NotificationDevSeed} (TASK-082 AC1, AC5). */
class NotificationDevSeedTest {

  private static final Instant NOW = Instant.parse("2026-12-17T03:00:00Z"); // 10:00 VN
  private static final LocalDate TODAY_VN = LocalDate.of(2026, 12, 17);

  private final AnnouncementRepository announcements = mock(AnnouncementRepository.class);
  private final NotificationRepository notifications = mock(NotificationRepository.class);
  private final OrganizationFacade organization = mock(OrganizationFacade.class);
  private final EmployeeFacade employees = mock(EmployeeFacade.class);
  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

  private final UUID groupId = UUID.randomUUID();
  private final UUID companyId = UUID.randomUUID();
  private final UUID rootUnitId = UUID.randomUUID();
  private final UUID managedUnitId = UUID.randomUUID();

  private final UUID adminEmpId = UUID.randomUUID();
  private final UUID hrEmpId = UUID.randomUUID();
  private final UUID managerEmpId = UUID.randomUUID();
  private final UUID staffEmpId = UUID.randomUUID();
  private final UUID noAccountEmpId = UUID.randomUUID();

  private final UUID adminAccountId = UUID.randomUUID();
  private final UUID hrAccountId = UUID.randomUUID();
  private final UUID managerAccountId = UUID.randomUUID();
  private final UUID staffAccountId = UUID.randomUUID();

  private NotificationDevSeed seeder;

  @BeforeEach
  void setUp() {
    seeder = new NotificationDevSeed(announcements, notifications, organization, employees, clock);
    when(organization.groupId()).thenReturn(groupId);
    when(organization.unitSubtree(managedUnitId)).thenReturn(Set.of(managedUnitId));
    when(organization.unitNames(List.of(managedUnitId)))
        .thenReturn(Map.of(managedUnitId, "Phòng Kinh doanh"));
    when(announcements.findByCompanyIdOrderByPublishedAtDesc(eq(companyId), any(Pageable.class)))
        .thenReturn(Page.empty());
    when(announcements.saveAndFlush(any(Announcement.class)))
        .thenAnswer(inv -> {
          Announcement entity = inv.getArgument(0);
          if (entity.getId() == null) {
            ReflectionTestUtils.setField(entity, "id", UUID.randomUUID());
          }
          return entity;
        });
  }

  @Test
  void seedsCompanyAndUnitAnnouncementsWithReadTrackingAndNoOutbox() {
    when(employees.profile(hrEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    hrEmpId, companyId, rootUnitId, "Nguyễn Thị HR", hrAccountId, null, true)));
    when(employees.profile(managerEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    managerEmpId,
                    companyId,
                    managedUnitId,
                    "Trần Văn Quản Lý",
                    managerAccountId,
                    null,
                    true)));
    when(employees.activeEmployees(companyId))
        .thenReturn(
            List.of(
                summary(adminEmpId, rootUnitId, "PIG00001", "Giám đốc", adminAccountId, true, null),
                summary(hrEmpId, rootUnitId, "PIG00002", "Nguyễn Thị HR", hrAccountId, true, null),
                summary(
                    managerEmpId,
                    managedUnitId,
                    "PIG00003",
                    "Trần Văn Quản Lý",
                    managerAccountId,
                    true,
                    null),
                summary(
                    staffEmpId,
                    managedUnitId,
                    "PIG00004",
                    "Lê Văn Nhân Viên",
                    staffAccountId,
                    true,
                    null),
                summary(
                    noAccountEmpId,
                    managedUnitId,
                    "PIG00005",
                    "Chưa có tài khoản",
                    null,
                    true,
                    null)));

    assertThat(seeder.order()).isEqualTo(90);

    seeder.seed(demoContext());

    ArgumentCaptor<Announcement> annCaptor = ArgumentCaptor.forClass(Announcement.class);
    verify(announcements, times(2)).saveAndFlush(annCaptor.capture());
    List<Announcement> savedAnnouncements = annCaptor.getAllValues();

    Announcement companyAnn = savedAnnouncements.get(0);
    assertThat(companyAnn.getTargetType()).isEqualTo(AnnouncementTargetType.COMPANY);
    assertThat(companyAnn.getTargetUnitId()).isNull();
    assertThat(companyAnn.getTargetUnitName()).isNull();
    assertThat(companyAnn.getAuthorAccountId()).isEqualTo(hrAccountId);
    assertThat(companyAnn.getAuthorName()).isEqualTo("Nguyễn Thị HR");
    assertThat(companyAnn.getPublishedAt()).isEqualTo(NOW.minus(Duration.ofDays(2)));
    assertThat(companyAnn.getRecipientCount()).isEqualTo(4);
    assertThat(companyAnn.getContent()).isEqualTo(HtmlSanitizer.clean(companyAnn.getContent()));

    Announcement unitAnn = savedAnnouncements.get(1);
    assertThat(unitAnn.getTargetType()).isEqualTo(AnnouncementTargetType.UNIT);
    assertThat(unitAnn.getTargetUnitId()).isEqualTo(managedUnitId);
    assertThat(unitAnn.getTargetUnitName()).isEqualTo("Phòng Kinh doanh");
    assertThat(unitAnn.getAuthorAccountId()).isEqualTo(managerAccountId);
    assertThat(unitAnn.getAuthorName()).isEqualTo("Trần Văn Quản Lý");
    assertThat(unitAnn.getPublishedAt()).isEqualTo(NOW.minus(Duration.ofDays(1)));
    assertThat(unitAnn.getRecipientCount()).isEqualTo(2);
    assertThat(unitAnn.getContent()).isEqualTo(HtmlSanitizer.clean(unitAnn.getContent()));

    List<Notification> savedNotifications = captureSavedNotifications();
    assertThat(savedNotifications).hasSize(6);
    assertThat(savedNotifications)
        .allSatisfy(n -> {
          assertThat(n.getKind()).isEqualTo(NotificationKind.ANNOUNCEMENT);
          assertThat(n.getEmailSentAt()).isNotNull();
          assertThat(n.getReferenceId()).isNull();
          assertThat(n.getTitle()).isNotBlank().hasSizeLessThanOrEqualTo(200);
          assertThat(n.getBody()).isNotBlank().hasSizeLessThanOrEqualTo(500);
          assertThat(n.getBody()).doesNotContain("<p>", "<strong>", "<ul>", "<li>");
        });

    List<Notification> companyNotifs =
        savedNotifications.stream()
            .filter(n -> companyAnn.getId().equals(n.getAnnouncementId()))
            .toList();
    assertThat(companyNotifs).hasSize(4);
    assertThat(companyNotifs)
        .extracting(Notification::getLink)
        .containsOnly("/announcements/" + companyAnn.getId());
    assertThat(companyNotifs)
        .filteredOn(n -> n.getReadAt() != null)
        .extracting(Notification::getRecipientAccountId)
        .containsExactlyInAnyOrder(hrAccountId, managerAccountId);
    assertThat(companyNotifs)
        .filteredOn(n -> n.getReadAt() == null)
        .extracting(Notification::getRecipientAccountId)
        .containsExactlyInAnyOrder(adminAccountId, staffAccountId);

    List<Notification> unitNotifs =
        savedNotifications.stream()
            .filter(n -> unitAnn.getId().equals(n.getAnnouncementId()))
            .toList();
    assertThat(unitNotifs).hasSize(2);
    assertThat(unitNotifs)
        .extracting(Notification::getLink)
        .containsOnly("/announcements/" + unitAnn.getId());
    assertThat(unitNotifs)
        .filteredOn(n -> n.getReadAt() != null)
        .extracting(Notification::getRecipientAccountId)
        .containsExactly(managerAccountId);
    assertThat(unitNotifs)
        .filteredOn(n -> n.getReadAt() == null)
        .extracting(Notification::getRecipientAccountId)
        .containsExactly(staffAccountId);
  }

  @Test
  void skipsSafelyWhenDemoAccountsMissingOrEmployeesInactive() {
    DevSeedContext context = demoContext();

    // Case 1: missing APP_SEED_PASSWORD => demo profiles have accountId == null
    when(employees.profile(hrEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(hrEmpId, companyId, rootUnitId, "HR", null, null, true)));
    when(employees.profile(managerEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    managerEmpId, companyId, managedUnitId, "Quản lý", null, null, true)));

    seeder.seed(context);

    verify(announcements, never()).saveAndFlush(any());
    verify(announcements, never()).save(any());
    verifyNoInteractions(notifications);

    // Case 2: active accounts exist, but inactive / already-left employees are excluded
    UUID leftYesterdayAccount = UUID.randomUUID();
    UUID inactiveAccount = UUID.randomUUID();
    UUID leavingTodayAccount = UUID.randomUUID();
    when(employees.profile(hrEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    hrEmpId, companyId, rootUnitId, "HR", hrAccountId, null, true)));
    when(employees.profile(managerEmpId))
        .thenReturn(
            Optional.of(
                new EmployeeProfile(
                    managerEmpId,
                    companyId,
                    managedUnitId,
                    "Quản lý",
                    managerAccountId,
                    null,
                    true)));
    when(employees.activeEmployees(companyId))
        .thenReturn(
            List.of(
                summary(hrEmpId, rootUnitId, "PIG00002", "HR", hrAccountId, true, null),
                summary(
                    managerEmpId,
                    managedUnitId,
                    "PIG00003",
                    "Quản lý",
                    managerAccountId,
                    true,
                    null),
                summary(
                    UUID.randomUUID(),
                    managedUnitId,
                    "PIG00006",
                    "Đã nghỉ hôm qua",
                    leftYesterdayAccount,
                    true,
                    TODAY_VN.minusDays(1)),
                summary(
                    UUID.randomUUID(),
                    managedUnitId,
                    "PIG00007",
                    "Không hoạt động",
                    inactiveAccount,
                    false,
                    null),
                summary(
                    UUID.randomUUID(),
                    managedUnitId,
                    "PIG00008",
                    "Nghỉ cuối hôm nay",
                    leavingTodayAccount,
                    true,
                    TODAY_VN)));

    seeder.seed(context);

    List<Notification> saved = captureSavedNotifications();
    assertThat(saved)
        .extracting(Notification::getRecipientAccountId)
        .doesNotContain(leftYesterdayAccount, inactiveAccount)
        .contains(hrAccountId, managerAccountId, leavingTodayAccount);
  }

  @Test
  void skipsCompanyWhenAnnouncementsAlreadyExist() {
    DevSeedContext context = demoContext();
    Announcement existing =
        new Announcement(
            groupId,
            companyId,
            new Announcement.Details(
                "Đã tồn tại",
                "<p>Nội dung</p>",
                AnnouncementTargetType.COMPANY,
                null,
                null,
                hrAccountId,
                "HR",
                NOW,
                1,
                List.of()));
    when(announcements.findByCompanyIdOrderByPublishedAtDesc(eq(companyId), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(existing)));

    seeder.seed(context);

    verify(announcements, never()).saveAndFlush(any());
    verify(announcements, never()).save(any());
    verifyNoInteractions(notifications);
    verifyNoInteractions(employees);
  }

  @SuppressWarnings("unchecked")
  private List<Notification> captureSavedNotifications() {
    ArgumentCaptor<Iterable<Notification>> batchCaptor = ArgumentCaptor.forClass(Iterable.class);
    verify(notifications, atLeastOnce()).saveAll(batchCaptor.capture());
    List<Notification> all = new ArrayList<>();
    for (Iterable<Notification> batch : batchCaptor.getAllValues()) {
      batch.forEach(all::add);
    }
    return all;
  }

  private DevSeedContext demoContext() {
    DevSeedContext context = new DevSeedContext();
    context.putCompany("PIG", companyId);
    context.putUnit("PIG", "CN-HN", rootUnitId);
    context.putUnit("PIG", "HN-KD", managedUnitId);
    context.putManagedUnit("PIG", "HN-KD");
    context.putAccountHolder("PIG", "admin", adminEmpId);
    context.putAccountHolder("PIG", "hr", hrEmpId);
    context.putAccountHolder("PIG", DevSeedContext.MANAGER_PREFIX, managerEmpId);
    context.putAccountHolder("PIG", DevSeedContext.STAFF_PREFIX, staffEmpId);
    return context;
  }

  private EmployeeSummary summary(
      UUID id,
      UUID unitId,
      String code,
      String fullName,
      UUID accountId,
      boolean working,
      LocalDate leavingOn) {
    return new EmployeeSummary(
        id,
        companyId,
        unitId,
        code,
        fullName,
        LocalDate.of(2020, 1, 1),
        accountId,
        working,
        leavingOn);
  }
}
