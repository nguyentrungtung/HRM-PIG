package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitLink;
import vn.hrmpig.workflow.internal.entity.ApproverKind;
import vn.hrmpig.workflow.internal.entity.RequestField;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RouteStep;

/**
 * Who approves each step of a request (BR-10 with TASK-026 Q1–Q4). Pure: it stores nothing, so the
 * route preview and sending a request (TASK-028) give the same answer.
 *
 * <ul>
 *   <li>A step whose condition does not hold is skipped (a missing value never holds).
 *   <li>Direct manager: the one set on the record, else the head of the submitter's unit (Q1).
 *   <li>An approver who is the submitter: the next head up the unit tree (Q2).
 *   <li>Nobody usable (none set, left, no login account) → company HR (BR-10, Q3).
 * </ul>
 */
@Component
class ApproverResolver {

  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final IdentityFacade identity;

  ApproverResolver(
      EmployeeFacade employees, OrganizationFacade organization, IdentityFacade identity) {
    this.employees = employees;
    this.organization = organization;
    this.identity = identity;
  }

  /**
   * The route of a request.
   *
   * @param type the request type
   * @param submitter who sends it; a working employee of the type's company
   * @param values field values by field id, numbers as text
   * @return one entry per configured step, in order
   */
  List<ResolvedStep> resolve(
      RequestType type, EmployeeProfile submitter, Map<UUID, String> values) {
    Context context =
        new Context(submitter, organization.unitAncestry(submitter.unitId()), type.getFields());
    List<ResolvedStep> route = new ArrayList<>();
    List<RouteStep> steps = type.getSteps();
    for (int i = 0; i < steps.size(); i++) {
      RouteStep step = steps.get(i);
      Assignment assignment =
          step.hasCondition() && !Conditions.holds(step, context.fields(), values)
              ? Assignment.skipped()
              : assign(step, context);
      route.add(assignment.at(i + 1, step.getApproverKind()));
    }
    return route;
  }

  private Assignment assign(RouteStep step, Context context) {
    return switch (step.getApproverKind()) {
      case COMPANY_HR -> companyHr(context, Note.NONE);
      case UNIT_HEAD -> headAt(0, context, Note.NONE);
      case PARENT_UNIT_HEAD -> headAt(1, context, Note.NONE);
      case DIRECT_MANAGER -> directManager(context);
      case EMPLOYEE -> named(step.getApproverEmployeeId(), context);
    };
  }

  private Assignment directManager(Context context) {
    UUID managerId = context.submitter().managerId();
    Optional<EmployeeProfile> manager =
        managerId == null ? Optional.empty() : usable(managerId, context);
    if (manager.isEmpty()) {
      return headAt(0, context, Note.FROM_UNIT_HEAD);
    }
    return isSubmitter(manager.get(), context)
        ? escalate(0, context)
        : person(manager.get(), Note.NONE);
  }

  private Assignment named(UUID employeeId, Context context) {
    Optional<EmployeeProfile> named = usable(employeeId, context);
    if (named.isEmpty()) {
      return companyHr(context, Note.NO_APPROVER);
    }
    return isSubmitter(named.get(), context)
        ? escalate(0, context)
        : person(named.get(), Note.NONE);
  }

  /** The head {@code level} steps above the submitter's unit (0 = the unit itself). */
  private Assignment headAt(int level, Context context, Note note) {
    Optional<EmployeeProfile> head = headOf(level, context);
    if (head.isEmpty()) {
      return companyHr(context, Note.NO_APPROVER);
    }
    return isSubmitter(head.get(), context)
        ? escalate(level + 1, context)
        : person(head.get(), note);
  }

  /** The first usable head from {@code level} up who is not the submitter; else company HR (Q2). */
  private Assignment escalate(int level, Context context) {
    for (int l = level; l < context.ancestry().size(); l++) {
      Optional<EmployeeProfile> head = headOf(l, context);
      if (head.isPresent() && !isSubmitter(head.get(), context)) {
        return person(head.get(), Note.ESCALATED);
      }
    }
    return companyHr(context, Note.ESCALATED);
  }

  private Optional<EmployeeProfile> headOf(int level, Context context) {
    if (level >= context.ancestry().size()) {
      return Optional.empty();
    }
    UUID head = context.ancestry().get(level).headEmployeeId();
    return head == null ? Optional.empty() : usable(head, context);
  }

  /** Accounts approving company-wide, never the submitter (Q3); none → nobody can approve. */
  private Assignment companyHr(Context context, Note note) {
    List<Approver> approvers =
        identity.companyApprovers(context.submitter().companyId()).stream()
            .filter(account -> !account.equals(context.submitter().accountId()))
            .sorted()
            .map(account ->
                employees
                    .profileByAccount(account)
                    .map(p -> new Approver(account, p.id(), p.fullName()))
                    .orElse(new Approver(account, null, null)))
            .toList();
    return new Assignment(
        approvers.isEmpty() ? Outcome.UNASSIGNED : Outcome.ASSIGNED, note, true, approvers);
  }

  /** A working employee of the submitter's company with a login account. */
  private Optional<EmployeeProfile> usable(UUID employeeId, Context context) {
    return employees
        .profile(employeeId)
        .filter(EmployeeProfile::working)
        .filter(p -> p.accountId() != null)
        .filter(p -> p.companyId().equals(context.submitter().companyId()));
  }

  private static boolean isSubmitter(EmployeeProfile approver, Context context) {
    return approver.id().equals(context.submitter().id());
  }

  private static Assignment person(EmployeeProfile approver, Note note) {
    return new Assignment(
        Outcome.ASSIGNED,
        note,
        false,
        List.of(new Approver(approver.accountId(), approver.id(), approver.fullName())));
  }

  /** What happened to a step. */
  enum Outcome {
    /** Someone approves it. */
    ASSIGNED,
    /** Its condition does not hold. */
    SKIPPED,
    /** It falls to company HR, but the company has no HR approver. */
    UNASSIGNED
  }

  /** Why a step went where it went. */
  enum Note {
    NONE,
    CONDITION_NOT_MET,
    /** No usable direct manager: the head of the unit (Q1). */
    FROM_UNIT_HEAD,
    /** The approver was the submitter: one level up (Q2). */
    ESCALATED,
    /** Nobody found: company HR (BR-10). */
    NO_APPROVER
  }

  /**
   * One approver.
   *
   * @param accountId login account
   * @param employeeId employee record, or {@code null}
   * @param name full name, or {@code null}
   */
  record Approver(UUID accountId, UUID employeeId, String name) {}

  /**
   * One resolved step.
   *
   * @param position position of the configured step, from 1
   * @param kind configured approver kind
   * @param outcome assigned, skipped or unassigned
   * @param note why
   * @param companyHr given to the company HR group (any one approves)
   * @param approvers who may approve; empty when skipped or unassigned
   */
  record ResolvedStep(
      int position,
      ApproverKind kind,
      Outcome outcome,
      Note note,
      boolean companyHr,
      List<Approver> approvers) {}

  private record Assignment(
      Outcome outcome, Note note, boolean companyHr, List<Approver> approvers) {

    static Assignment skipped() {
      return new Assignment(Outcome.SKIPPED, Note.CONDITION_NOT_MET, false, List.of());
    }

    ResolvedStep at(int position, ApproverKind kind) {
      return new ResolvedStep(position, kind, outcome, note, companyHr, approvers);
    }
  }

  private record Context(
      EmployeeProfile submitter, List<UnitLink> ancestry, List<RequestField> fields) {}

  /** Step conditions on number and select fields (TASK-026 Q4). */
  static final class Conditions {

    private Conditions() {}

    static boolean holds(RouteStep step, List<RequestField> fields, Map<UUID, String> values) {
      String raw = values.get(step.getConditionFieldId());
      Optional<RequestField> field =
          fields.stream()
              .filter(f -> f.getFieldId().equals(step.getConditionFieldId()))
              .findFirst();
      if (raw == null || raw.isBlank() || field.isEmpty()) {
        return false;
      }
      String value = raw.strip();
      return switch (field.get().getType()) {
        case NUMBER -> compareNumbers(step, value);
        case SELECT -> matches(step, value);
        default -> false;
      };
    }

    private static boolean compareNumbers(RouteStep step, String value) {
      if (!RequestTypeRules.isNumber(value)) {
        return false;
      }
      int order = new BigDecimal(value).compareTo(new BigDecimal(step.getConditionValue()));
      return switch (step.getConditionOperator()) {
        case EQ -> order == 0;
        case NE -> order != 0;
        case GT -> order > 0;
        case GE -> order >= 0;
        case LT -> order < 0;
        case LE -> order <= 0;
      };
    }

    private static boolean matches(RouteStep step, String value) {
      boolean equal = value.equals(step.getConditionValue());
      return switch (step.getConditionOperator()) {
        case EQ -> equal;
        case NE -> !equal;
        default -> false;
      };
    }
  }
}
