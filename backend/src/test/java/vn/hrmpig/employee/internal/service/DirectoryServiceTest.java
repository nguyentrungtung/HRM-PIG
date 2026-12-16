package vn.hrmpig.employee.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import vn.hrmpig.employee.internal.dto.DirectoryEntry;
import vn.hrmpig.employee.internal.dto.DirectoryFilter;
import vn.hrmpig.employee.internal.entity.Assignment;
import vn.hrmpig.employee.internal.entity.AssignmentKind;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.repository.AssignmentRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

class DirectoryServiceTest {

  private static final UUID GROUP_ID = UUID.randomUUID();
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-16T18:00:00Z"), ZoneOffset.UTC);
  private static final LocalDate VN_TODAY = LocalDate.of(2026, 12, 17);

  private final EmployeeRepository employees = mock(EmployeeRepository.class);
  private final AssignmentRepository assignments = mock(AssignmentRepository.class);
  private final OrganizationFacade organization = mock(OrganizationFacade.class);
  private final CurrentTenant tenant = new CurrentTenant(List.of());
  private final PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);

  private DirectoryService newService() {
    when(organization.groupId()).thenReturn(GROUP_ID);
    when(txManager.getTransaction(any(TransactionDefinition.class)))
        .thenAnswer(inv -> new SimpleTransactionStatus());
    return new DirectoryService(employees, assignments, organization, tenant, txManager, CLOCK);
  }

  @Test
  @SuppressWarnings("unchecked")
  void escapesLikeWildcardsAndClampsPageSize() {
    final DirectoryService service = newService();
    UUID companyId = UUID.randomUUID();
    UUID primaryUnitId = UUID.randomUUID();
    UUID concurrentUnitId = UUID.randomUUID();
    UUID empId = UUID.randomUUID();

    assertThat(DirectoryService.likePattern(" 100%_test\\a ")).isEqualTo("%100\\%\\_test\\\\a%");

    Employee emp = mock(Employee.class);
    when(emp.getId()).thenReturn(empId);
    when(emp.getFullName()).thenReturn("Nguyễn Văn A");
    when(emp.getJobTitle()).thenReturn("Chuyên viên");
    when(emp.getUnitId()).thenReturn(primaryUnitId);
    when(emp.getCompanyId()).thenReturn(companyId);
    when(emp.getEmail()).thenReturn("vana@example.com");
    when(emp.getPhone()).thenReturn("0901234567");

    Assignment concurrent = mock(Assignment.class);
    when(concurrent.getEmployeeId()).thenReturn(empId);
    when(concurrent.getUnitId()).thenReturn(concurrentUnitId);
    when(concurrent.getJobTitle()).thenReturn("Trưởng nhóm dự án");
    when(concurrent.getKind()).thenReturn(AssignmentKind.CONCURRENT);

    when(organization.unitIdsMatchingName("100%_test\\a")).thenReturn(java.util.Set.of());
    when(employees.findAll(any(Specification.class), any(Pageable.class)))
        .thenAnswer(inv -> {
          assertThat(tenant.get()).isEqualTo(TenantContext.wholeGroup(GROUP_ID));
          Pageable p = inv.getArgument(1);
          return new PageImpl<>(List.of(emp), p, 1);
        });
    when(assignments.findActiveConcurrentByEmployeeIds(List.of(empId), VN_TODAY))
        .thenReturn(List.of(concurrent));
    when(organization.unitNames(any()))
        .thenReturn(Map.of(primaryUnitId, "Phòng A", concurrentUnitId, "Phòng B"));
    when(organization.companyNames(any())).thenReturn(Map.of(companyId, "Công ty PIG"));

    PageResponse<DirectoryEntry> result =
        service.search(new DirectoryFilter("100%_test\\a", null, null, null), -2, 500);

    ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
    verify(employees).findAll(any(Specification.class), pageableCaptor.capture());
    assertThat(pageableCaptor.getValue().getPageNumber()).isZero();
    assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(PageResponse.MAX_SIZE);

    assertThat(result.content())
        .singleElement()
        .satisfies(entry -> {
          assertThat(entry.fullName()).isEqualTo("Nguyễn Văn A");
          assertThat(entry.unitName()).isEqualTo("Phòng A");
          assertThat(entry.companyName()).isEqualTo("Công ty PIG");
          assertThat(entry.concurrentPosts())
              .containsExactly(
                  new DirectoryEntry.ConcurrentPost(
                      concurrentUnitId, "Phòng B", "Trưởng nhóm dự án"));
        });
  }
}
