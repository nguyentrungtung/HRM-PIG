package vn.hrmpig.workflow.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitLink;
import vn.hrmpig.workflow.internal.entity.ApproverKind;
import vn.hrmpig.workflow.internal.entity.ConditionOperator;
import vn.hrmpig.workflow.internal.entity.FieldType;
import vn.hrmpig.workflow.internal.entity.RequestField;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeStatus;
import vn.hrmpig.workflow.internal.entity.RouteStep;
import vn.hrmpig.workflow.internal.service.ApproverResolver.Note;
import vn.hrmpig.workflow.internal.service.ApproverResolver.Outcome;
import vn.hrmpig.workflow.internal.service.ApproverResolver.ResolvedStep;

/**
 * BR-10 with TASK-026 Q1–Q4 (AC4–AC8): unit tree root → parent → unit, each with a head; "Nghỉ phép
 * năm" with step 1 = direct manager and step 2 = parent unit head when days &gt; 3.
 */
class ApproverResolverTest {

  private static final UUID COMPANY = UUID.randomUUID();
  private static final UUID ROOT = UUID.randomUUID();
  private static final UUID PARENT = UUID.randomUUID();
  private static final UUID UNIT = UUID.randomUUID();
  private static final UUID DAYS = UUID.randomUUID();

  private final EmployeeFacade employees = mock(EmployeeFacade.class);
  private final OrganizationFacade organization = mock(OrganizationFacade.class);
  private final IdentityFacade identity = mock(IdentityFacade.class);
  private final ApproverResolver resolver = new ApproverResolver(employees, organization, identity);

  private final Map<UUID, EmployeeProfile> people = new HashMap<>();
  private final Map<UUID, UUID> heads = new HashMap<>();
  private EmployeeProfile director;
  private EmployeeProfile chief;
  private EmployeeProfile lead;
  private EmployeeProfile staff;
  private EmployeeProfile hr;

  @BeforeEach
  void tree() {
    director = person("Giám đốc", ROOT, null);
    chief = person("Trưởng phòng", PARENT, null);
    lead = person("Trưởng nhóm", UNIT, null);
    staff = person("Nhân viên", UNIT, null);
    hr = person("HR", ROOT, null);
    heads.put(ROOT, director.id());
    heads.put(PARENT, chief.id());
    heads.put(UNIT, lead.id());
    when(employees.profile(any()))
        .thenAnswer(call -> Optional.ofNullable(people.get(call.<UUID>getArgument(0))));
    when(employees.profileByAccount(any()))
        .thenAnswer(call ->
            people.values().stream()
                .filter(p -> call.<UUID>getArgument(0).equals(p.accountId()))
                .findFirst());
    when(organization.unitAncestry(any()))
        .thenAnswer(call -> {
          List<UnitLink> links = new ArrayList<>();
          chainFrom(call.getArgument(0)).forEach(id -> links.add(new UnitLink(id, heads.get(id))));
          return links;
        });
    when(identity.companyApprovers(COMPANY)).thenAnswer(call -> Set.of(hr.accountId()));
  }

  // ------------------------------------------------------------------------- AC4, AC5

  @Test
  void skipsStepWhenConditionFails() {
    List<ResolvedStep> route = resolver.resolve(annualLeave(), staff, days("2"));

    assertThat(route.get(0).outcome()).isEqualTo(Outcome.ASSIGNED);
    assertThat(approver(route.get(0))).isEqualTo(lead.accountId());
    assertThat(route.get(1).outcome()).isEqualTo(Outcome.SKIPPED);
    assertThat(route.get(1).note()).isEqualTo(Note.CONDITION_NOT_MET);
  }

  @Test
  void takesConditionalStepWhenConditionHolds() {
    List<ResolvedStep> route = resolver.resolve(annualLeave(), staff, days("5"));

    assertThat(approver(route.get(0))).isEqualTo(lead.accountId());
    assertThat(route.get(1).outcome()).isEqualTo(Outcome.ASSIGNED);
    assertThat(approver(route.get(1))).isEqualTo(chief.accountId());
  }

  @Test
  void conditionBoundaryAndMissingValue() {
    assertThat(resolver.resolve(annualLeave(), staff, days("3")).get(1).outcome())
        .isEqualTo(Outcome.SKIPPED);
    assertThat(resolver.resolve(annualLeave(), staff, days("3.5")).get(1).outcome())
        .isEqualTo(Outcome.ASSIGNED);
    assertThat(resolver.resolve(annualLeave(), staff, Map.of()).get(1).outcome())
        .isEqualTo(Outcome.SKIPPED);
    assertThat(resolver.resolve(annualLeave(), staff, days("năm")).get(1).outcome())
        .isEqualTo(Outcome.SKIPPED);
  }

  // ------------------------------------------------------------------------------ AC6

  @Test
  void escalatesWhenApproverIsSubmitter() {
    EmployeeProfile chiefInUnit = person("Trưởng phòng ngồi ở nhóm", UNIT, null);
    heads.put(PARENT, chiefInUnit.id());

    List<ResolvedStep> route = resolver.resolve(annualLeave(), chiefInUnit, days("5"));

    assertThat(approver(route.get(1))).isEqualTo(director.accountId());
    assertThat(route.get(1).note()).isEqualTo(Note.ESCALATED);
  }

  @Test
  void escalatesWhenSubmitterHeadsOwnUnit() {
    List<ResolvedStep> route = resolver.resolve(annualLeave(), lead, days("1"));

    assertThat(approver(route.get(0))).isEqualTo(chief.accountId());
    assertThat(route.get(0).note()).isEqualTo(Note.ESCALATED);
  }

  @Test
  void fallsBackToHrAtTreeRoot() {
    List<ResolvedStep> route =
        resolver.resolve(type(RouteStep.always(ApproverKind.UNIT_HEAD)), director, Map.of());

    assertThat(route.get(0).companyHr()).isTrue();
    assertThat(approver(route.get(0))).isEqualTo(hr.accountId());
    assertThat(route.get(0).note()).isEqualTo(Note.ESCALATED);
  }

  // ------------------------------------------------------------------------- AC7, AC8

  @Test
  void fallsBackToCompanyHr() {
    heads.remove(UNIT);

    List<ResolvedStep> route = resolver.resolve(annualLeave(), staff, days("1"));

    assertThat(route.get(0).companyHr()).isTrue();
    assertThat(route.get(0).note()).isEqualTo(Note.NO_APPROVER);
    assertThat(route.get(0).approvers()).extracting(ApproverResolver.Approver::name).contains("HR");
  }

  @Test
  void directManagerFallsBackToUnitHead() {
    List<ResolvedStep> route = resolver.resolve(annualLeave(), staff, days("1"));

    assertThat(approver(route.get(0))).isEqualTo(lead.accountId());
    assertThat(route.get(0).note()).isEqualTo(Note.FROM_UNIT_HEAD);
  }

  @Test
  void directManagerWinsOverUnitHead() {
    EmployeeProfile mentor = person("Người hướng dẫn", PARENT, null);
    EmployeeProfile junior = person("Thực tập", UNIT, mentor.id());

    List<ResolvedStep> route = resolver.resolve(annualLeave(), junior, days("1"));

    assertThat(approver(route.get(0))).isEqualTo(mentor.accountId());
    assertThat(route.get(0).note()).isEqualTo(Note.NONE);
  }

  @Test
  void ignoresInactiveOrAccountlessApprover() {
    EmployeeProfile gone = leaver("Đã nghỉ", PARENT);
    EmployeeProfile junior = person("Thực tập", UNIT, gone.id());
    EmployeeProfile noLogin = withoutAccount("Chưa có tài khoản", UNIT);
    heads.put(UNIT, noLogin.id());

    List<ResolvedStep> route = resolver.resolve(annualLeave(), junior, days("1"));

    assertThat(route.get(0).companyHr()).isTrue();
    assertThat(route.get(0).note()).isEqualTo(Note.NO_APPROVER);
  }

  // ---------------------------------------------------------------------- other kinds

  @Test
  void namedEmployeeAndCompanyHr() {
    EmployeeProfile accountant = person("Kế toán trưởng", ROOT, null);
    RequestType type =
        type(
            new RouteStep(ApproverKind.EMPLOYEE, accountant.id(), null, null, null),
            RouteStep.always(ApproverKind.COMPANY_HR));

    List<ResolvedStep> route = resolver.resolve(type, staff, Map.of());

    assertThat(approver(route.get(0))).isEqualTo(accountant.accountId());
    assertThat(route.get(1).companyHr()).isTrue();
    assertThat(approver(route.get(1))).isEqualTo(hr.accountId());
  }

  @Test
  void hrNeverApprovesOwnRequest() {
    List<ResolvedStep> route =
        resolver.resolve(type(RouteStep.always(ApproverKind.COMPANY_HR)), hr, Map.of());

    assertThat(route.get(0).outcome()).isEqualTo(Outcome.UNASSIGNED);
    assertThat(route.get(0).approvers()).isEmpty();
  }

  @Test
  void selectConditionComparesChoice() {
    UUID kind = UUID.randomUUID();
    RequestType type = new RequestType(UUID.randomUUID(), COMPANY, null, RequestTypeStatus.ACTIVE);
    type.define(
        "Nghỉ chế độ",
        null,
        List.of(
            new RequestField(
                kind, "Loại", FieldType.SELECT, true, List.of("Ốm", "Thai sản"), null)),
        List.of(new RouteStep(ApproverKind.COMPANY_HR, null, kind, ConditionOperator.NE, "Ốm")));

    assertThat(resolver.resolve(type, staff, Map.of(kind, "Ốm")).get(0).outcome())
        .isEqualTo(Outcome.SKIPPED);
    assertThat(resolver.resolve(type, staff, Map.of(kind, "Thai sản")).get(0).outcome())
        .isEqualTo(Outcome.ASSIGNED);
  }

  // ------------------------------------------------------------------------ fixtures

  /** Step 1 direct manager; step 2 head of the parent unit when "Số ngày nghỉ" &gt; 3. */
  private static RequestType annualLeave() {
    RequestType type = new RequestType(UUID.randomUUID(), COMPANY, null, RequestTypeStatus.ACTIVE);
    type.define(
        "Nghỉ phép năm",
        null,
        List.of(new RequestField(DAYS, "Số ngày nghỉ", FieldType.NUMBER, true, List.of(), "days")),
        List.of(
            RouteStep.always(ApproverKind.DIRECT_MANAGER),
            new RouteStep(ApproverKind.PARENT_UNIT_HEAD, null, DAYS, ConditionOperator.GT, "3")));
    return type;
  }

  private static RequestType type(RouteStep... steps) {
    RequestType type = new RequestType(UUID.randomUUID(), COMPANY, null, RequestTypeStatus.ACTIVE);
    type.define("Loại", null, List.of(), List.of(steps));
    return type;
  }

  private static Map<UUID, String> days(String value) {
    return Map.of(DAYS, value);
  }

  private static UUID approver(ResolvedStep step) {
    assertThat(step.approvers()).hasSize(1);
    return step.approvers().get(0).accountId();
  }

  private static List<UUID> chainFrom(UUID unit) {
    if (unit.equals(UNIT)) {
      return List.of(UNIT, PARENT, ROOT);
    }
    if (unit.equals(PARENT)) {
      return List.of(PARENT, ROOT);
    }
    return List.of(ROOT);
  }

  private EmployeeProfile person(String name, UUID unit, UUID managerId) {
    return add(
        new EmployeeProfile(
            UUID.randomUUID(), COMPANY, unit, name, UUID.randomUUID(), managerId, true));
  }

  private EmployeeProfile leaver(String name, UUID unit) {
    return add(
        new EmployeeProfile(
            UUID.randomUUID(), COMPANY, unit, name, UUID.randomUUID(), null, false));
  }

  private EmployeeProfile withoutAccount(String name, UUID unit) {
    return add(new EmployeeProfile(UUID.randomUUID(), COMPANY, unit, name, null, null, true));
  }

  private EmployeeProfile add(EmployeeProfile profile) {
    people.put(profile.id(), profile);
    return profile;
  }
}
