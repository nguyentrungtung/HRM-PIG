package vn.hrmpig.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.util.List;
import java.util.UUID;
import org.hibernate.Filter;
import org.hibernate.Session;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.hrmpig.notification.internal.entity.Notification;
import vn.hrmpig.notification.internal.entity.NotificationKind;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.PayrollFacade;
import vn.hrmpig.payroll.PayrollRunClosed;
import vn.hrmpig.shared.tenant.CurrentTenant;

/** Unit tests for {@link PayrollNotificationListener} (BR-30, AC10). */
class PayrollNotificationListenerTest {

  @Test
  void publishesPayslipNotificationWithoutAnySalaryFigures() {
    NotificationService notifications = mock(NotificationService.class);
    PayrollFacade payroll = mock(PayrollFacade.class);
    OrganizationFacade orgs = mock(OrganizationFacade.class);
    CurrentTenant tenant = new CurrentTenant(List.of());
    EntityManager em = mockEntityManager();

    UUID groupId = UUID.randomUUID();
    UUID companyId = UUID.randomUUID();
    UUID runId = UUID.randomUUID();
    UUID acc1 = UUID.randomUUID();
    UUID acc2 = UUID.randomUUID();
    when(orgs.groupId()).thenReturn(groupId);
    when(payroll.payslipRecipientAccountIds(companyId, runId)).thenReturn(List.of(acc1, acc2));

    PayrollNotificationListener listener =
        new PayrollNotificationListener(notifications, payroll, orgs, tenant, em);
    listener.on(new PayrollRunClosed(runId, companyId, "2027-03"));

    ArgumentCaptor<Notification.Details> captor =
        ArgumentCaptor.forClass(Notification.Details.class);
    verify(notifications)
        .createAndQueueEmails(
            eq(groupId), eq(companyId), eq(List.of(acc1, acc2)), captor.capture());
    Notification.Details details = captor.getValue();
    assertThat(details.kind()).isEqualTo(NotificationKind.PAYSLIP_PUBLISHED);
    assertThat(details.title()).contains("03/2027");
    assertThat(details.body()).contains("03/2027").doesNotContain("VND").doesNotContain("đồng");
    assertThat(details.link()).isEqualTo("/my-payslips?month=2027-03");
    assertThat(details.referenceId()).isEqualTo(runId);
  }

  @Test
  void skipsWhenPayrollRunHasNoLinkedRecipients() {
    EntityManager em = mockEntityManager();
    UUID groupId = UUID.randomUUID();
    UUID companyId = UUID.randomUUID();
    UUID runId = UUID.randomUUID();
    OrganizationFacade orgs = mock(OrganizationFacade.class);
    when(orgs.groupId()).thenReturn(groupId);
    PayrollFacade payroll = mock(PayrollFacade.class);
    when(payroll.payslipRecipientAccountIds(companyId, runId)).thenReturn(List.of());
    NotificationService notifications = mock(NotificationService.class);

    new PayrollNotificationListener(notifications, payroll, orgs, new CurrentTenant(List.of()), em)
        .on(new PayrollRunClosed(runId, companyId, "2027-03"));

    verifyNoInteractions(notifications);
  }

  private static EntityManager mockEntityManager() {
    Filter filter = mock(Filter.class);
    when(filter.setParameter(any(), any())).thenReturn(filter);
    Session session = mock(Session.class);
    when(session.enableFilter(any())).thenReturn(filter);
    Query query = mock(Query.class);
    when(query.setParameter(any(String.class), any())).thenReturn(query);
    EntityManager em = mock(EntityManager.class);
    when(em.unwrap(Session.class)).thenReturn(session);
    when(em.createNativeQuery(any(String.class))).thenReturn(query);
    return em;
  }
}
